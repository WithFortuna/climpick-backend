package com.limbing.limbing.rank.internal.segment.service.kog;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.GymDifficultyInfo;
import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;
import com.limbing.limbing.rank.internal.segment.service.common.BoardEntry;
import com.limbing.limbing.rank.internal.segment.service.common.WithdrawnUserExcluder;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] KOG 순위를 DB 에서 계산한다 (RANK-005 ⑧). 캐시는 모른다.
 *
 * <p>탈퇴자 제외 → 사용자별 집계({@link KogEntry}) → 레이팅 → 순위. 사용자 × 난이도로 펼쳐진 완등 행을 사용자별로
 * 모아야 해서, 세 보드 가운데 KOG 만 집계 단계가 있다.
 *
 * <p>메서드마다 읽기 전용 트랜잭션을 연다. 캐시는 {@link KogStandingsLoader} 가 트랜잭션 밖에서 다루고, 캐시 미스일
 * 때만 이 메서드들을 부른다. 성취 평가처럼 이미 트랜잭션 안에서 불리면 그 트랜잭션에 참여한다.
 */
@Component
@RequiredArgsConstructor
class KogStandingsRanker {

    private final ClassificationApi classificationApi;
    private final StandardDifficultyApi standardDifficultyApi;
    private final WithdrawnUserExcluder withdrawnUserExcluder;

    /**
     * 통합 난이도 미매핑 암장(SYSTEM-006 ③)은 {@code score_value} 를 낼 수 없어 KOG 가 없다. 일부만 매핑된
     * 암장은 열고, 미매핑 난이도의 기록만 표본에서 뺀다(10.1 ①).
     */
    @Transactional(readOnly = true)
    public boolean hasMappedDifficulty(Long gymId) {
        return classificationApi.getConfirmedDifficulties(gymId).stream()
                .map(GymDifficultyInfo::standardDifficultyId)
                .anyMatch(standardDifficultyId -> standardDifficultyId != null);
    }

    /** @param rows Champion 칩과 나눠 쓰는 (사용자, 암장 난이도) 별 완등 집계. 캐시를 거쳐 오므로 호출자가 넘긴다 */
    @Transactional(readOnly = true)
    public KogStandings rankKog(List<UserDifficultyCompletionRow> rows) {
        List<KogEntry> entries = scoreKog(withdrawnUserExcluder.exclude(rows, UserDifficultyCompletionRow::userId));
        return new KogStandings(true, BoardEntry.rankByScore(entries));
    }

    /** 완등 행을 사용자별로 모은 뒤, 표본이 있는 사용자에게만 레이팅을 매긴다. */
    private List<KogEntry> scoreKog(List<UserDifficultyCompletionRow> rows) {
        return rateUsersWithSamples(aggregateKogByUser(rows));
    }

    /** 사용자 × 난이도로 펼쳐진 완등 행을 사용자별 KOG 누적(점수 합·표본 수·완등 수·최고 난이도)으로 모은다. */
    private Collection<KogEntry> aggregateKogByUser(List<UserDifficultyCompletionRow> rows) {
        Map<Long, StandardDifficultyInfo> standardByGymDifficulty = standardDifficultiesOf(rows);
        Map<Long, KogEntry> entryByUser = new HashMap<>();
        for (UserDifficultyCompletionRow row : rows) {
            entryByUser.computeIfAbsent(row.userId(), KogEntry::new)
                    .add(standardByGymDifficulty.get(row.gymDifficultyId()), row.completedCount());
        }
        return entryByUser.values();
    }

    /** 표본이 하나라도 있는 사용자만 레이팅을 매긴다. 매핑된 완등이 없으면 레이팅이 없어 순위에 들지 않는다. */
    private static List<KogEntry> rateUsersWithSamples(Collection<KogEntry> entries) {
        return entries.stream()
                .filter(KogEntry::hasSample)
                .map(KogEntry::rate)
                .toList();
    }

    private Map<Long, StandardDifficultyInfo> standardDifficultiesOf(List<UserDifficultyCompletionRow> rows) {
        Set<Long> gymDifficultyIds = rows.stream().map(UserDifficultyCompletionRow::gymDifficultyId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (gymDifficultyIds.isEmpty()) {
            return Map.of();
        }
        return standardDifficultyApi.getStandardDifficulties(gymDifficultyIds).entrySet().stream()
                .filter(entry -> entry.getValue().isPresent())
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().get()));
    }
}
