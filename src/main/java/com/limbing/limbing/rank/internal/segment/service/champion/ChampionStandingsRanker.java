package com.limbing.limbing.rank.internal.segment.service.champion;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.GymDifficultyInfo;
import com.limbing.limbing.rank.internal.segment.repository.SegmentBoardQueryRepository;
import com.limbing.limbing.rank.internal.segment.repository.UserCompletionRow;
import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;
import com.limbing.limbing.rank.internal.segment.service.common.BoardEntry;
import com.limbing.limbing.rank.internal.segment.service.common.WithdrawnUserExcluder;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] Champion 난이도 축(칩)과 난이도별 순위를 DB 에서 계산한다 (RANK-005 ⑧). 캐시는 모른다.
 *
 * <p>순위는 행 조회 → 탈퇴자 제외 → 점수 계산 → 순위. 쿼리가 이미 사용자별로 모아 오므로 행 하나가 곧 한 사용자다.
 *
 * <p>메서드마다 읽기 전용 트랜잭션을 연다. 캐시는 {@link ChampionStandingsLoader} 가 트랜잭션 밖에서 다룬다. 성취
 * 평가처럼 이미 트랜잭션 안에서 불리면 그 트랜잭션에 참여한다.
 */
@Component
@RequiredArgsConstructor
class ChampionStandingsRanker {

    private final SegmentBoardQueryRepository segmentBoardQueryRepository;
    private final ClassificationApi classificationApi;
    private final WithdrawnUserExcluder withdrawnUserExcluder;

    /**
     * Champion 축. 칩은 탈퇴자를 뺀 모집단의 완등으로 정한다 — 탈퇴자만 완등한 난이도를 칩으로 내면 누르자마자
     * 빈 보드다.
     *
     * @param rows KOG 와 나눠 쓰는 (사용자, 암장 난이도) 별 완등 집계. 캐시를 거쳐 오므로 호출자가 넘긴다
     */
    @Transactional(readOnly = true)
    public ChampionAxis championAxis(Long gymId, List<UserDifficultyCompletionRow> rows) {
        List<ChampionAxis.Difficulty> difficulties = confirmedDifficulties(gymId);
        List<ChampionAxis.Difficulty> chips = selectChips(difficulties,
                withdrawnUserExcluder.exclude(rows, UserDifficultyCompletionRow::userId));
        return new ChampionAxis(difficulties, chips);
    }

    @Transactional(readOnly = true)
    public ChampionStandings rankChampion(Long gymId, ClimbDateWindow window, Long gymDifficultyId) {
        List<UserCompletionRow> rows =
                segmentBoardQueryRepository.countCompletionsByUser(gymId, window, gymDifficultyId);
        List<ChampionEntry> entries = scoreChampion(withdrawnUserExcluder.exclude(rows, UserCompletionRow::userId));
        return new ChampionStandings(BoardEntry.rankByScore(entries));
    }

    /** 완등 수가 곧 점수라 따로 계산할 것은 없다. */
    private static List<ChampionEntry> scoreChampion(List<UserCompletionRow> rows) {
        return rows.stream()
                .map(row -> new ChampionEntry(row.userId(), row.completedCount(), row.lastClimbDate()))
                .toList();
    }

    /**
     * 확정된 난이도만이다. 검수 대기 난이도는 검수가 확정될 때 비로소 보드에 들고, 비활성 난이도는 기록이 있어도
     * 축에 없다(USER-008 ④ 홈짐 카드와 같은 축).
     */
    private List<ChampionAxis.Difficulty> confirmedDifficulties(Long gymId) {
        return classificationApi.getConfirmedDifficulties(gymId).stream()
                .map(ChampionStandingsRanker::toAxisDifficulty)
                .sorted(Comparator.comparingInt(ChampionAxis.Difficulty::sortOrder)
                        .thenComparing(ChampionAxis.Difficulty::gymDifficultyId))
                .toList();
    }

    /** 기간 안에 완등이 1건 이상인 난이도만 칩으로 낸다. 축의 순서(쉬운 것부터)를 그대로 따른다. */
    private static List<ChampionAxis.Difficulty> selectChips(List<ChampionAxis.Difficulty> difficulties,
                                                             List<UserDifficultyCompletionRow> rows) {
        Set<Long> completedDifficultyIds = completedDifficultyIdsOf(rows);
        return difficulties.stream()
                .filter(difficulty -> completedDifficultyIds.contains(difficulty.gymDifficultyId()))
                .toList();
    }

    private static Set<Long> completedDifficultyIdsOf(List<UserDifficultyCompletionRow> rows) {
        return rows.stream()
                .map(UserDifficultyCompletionRow::gymDifficultyId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private static ChampionAxis.Difficulty toAxisDifficulty(GymDifficultyInfo info) {
        return new ChampionAxis.Difficulty(info.gymDifficultyId(), info.naming().type(), info.naming().name(),
                info.naming().hexCode(), info.sortOrder());
    }
}
