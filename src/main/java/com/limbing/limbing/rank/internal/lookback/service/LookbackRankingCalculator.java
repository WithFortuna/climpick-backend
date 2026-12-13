package com.limbing.limbing.rank.internal.lookback.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackExcludedReason;
import com.limbing.limbing.rank.internal.lookback.repository.LookbackQueryRepository;
import com.limbing.limbing.rank.internal.lookback.repository.UserDifficultyCountRow;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.Ranking;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserAttributeFilter;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 톺아보기 순위 산출 (RANK-004 ①~⑤, ⑧).
 *
 * <p>캐시는 모른다 — 순위 캐시는 {@link LookbackRankingCache} 가 트랜잭션 밖에서 다루고, 캐시 미스일 때만
 * {@link #compute} 를 부른다. DB 를 읽는 메서드는 각각 읽기 전용 트랜잭션을 연다.
 */
@Component
@RequiredArgsConstructor
class LookbackRankingCalculator {

    /**
     * 모집단이 이보다 크면 {@code user_id IN (...)} 을 쓰지 않고 기간 전체를 집계한 뒤 Java 에서 거른다 —
     * 수만 개의 바인드 파라미터는 MySQL 옵티마이저가 범위 스캔을 포기하게 만든다.
     */
    static final int DEFAULT_MAX_IN_CLAUSE_SIZE = 1_000;

    /** 통합 테스트가 Java 거름 경로를 작은 모집단으로 태우려고 낮춘다. 운영에서는 바꾸지 않는다. */
    int maxInClauseSize = DEFAULT_MAX_IN_CLAUSE_SIZE;

    private final LookbackQueryRepository lookbackQueryRepository;
    private final StandardDifficultyApi standardDifficultyApi;
    private final UserApi userApi;

    /**
     * 순위에 있으면 그 값을, 없으면 이유를 돌려준다. 판정 순서는 조건 미입력 → 구간 밖 → 표본 없음이다. 미입력이
     * 먼저인 이유는 사용자가 프로필 입력으로 바로 해소할 수 있어서다. 셋 다 아닌데 빠졌다면 캐시가 만들어진 뒤
     * 첫 표본을 올린 경우라(TTL 안의 지연) 이유 코드를 붙이지 않는다.
     *
     * @param ownTotal 순위에 없을 때만 부른다. 상세 화면은 이미 읽은 내 표본으로 채운다
     */
    @Transactional(readOnly = true)
    LookbackStanding standingOf(LookbackCriteria criteria, LookbackRanking ranking, Supplier<SampleTotal> ownTotal) {
        Optional<LookbackEntry> entry = ranking.entryOf(criteria.viewerId());
        if (entry.isPresent()) {
            return new LookbackStanding(entry.get().rank(), null, entry.get().rating(), entry.get().sampleCount());
        }
        SampleTotal total = ownTotal.get();
        UserAttributeFilter filter = criteria.attributeFilter();
        if (!filter.isEmpty() && !userApi.hasAttributesFor(criteria.viewerId(), filter)) {
            return new LookbackStanding(null, LookbackExcludedReason.MISSING_ATTRIBUTE, total.ratingOrNull(),
                    total.sampleCount());
        }
        if (!filter.isEmpty() && userApi.filterUserIdsByAttributes(Set.of(criteria.viewerId()), filter).isEmpty()) {
            return new LookbackStanding(null, LookbackExcludedReason.OUT_OF_FILTER, total.ratingOrNull(),
                    total.sampleCount());
        }
        if (total.sampleCount() < 1) {
            return new LookbackStanding(null, LookbackExcludedReason.UNRANKED, null, 0);
        }
        return new LookbackStanding(null, null, total.ratingOrNull(), total.sampleCount());
    }

    @Transactional(readOnly = true)
    SampleTotal totalOf(Long userId, ClimbDateWindow period) {
        return totalsByUser(lookbackQueryRepository.countSamplesByUserAndDifficulty(period, Set.of(userId)))
                .getOrDefault(userId, SampleTotal.EMPTY);
    }

    /** 순위를 새로 집계한다. 캐시 미스일 때 {@link LookbackRankingCache} 가 부른다. */
    @Transactional(readOnly = true)
    LookbackRanking compute(LookbackCriteria criteria) {
        UserAttributeFilter filter = criteria.attributeFilter();
        Set<Long> candidates = criteria.scopeUserIds();
        if (!filter.isEmpty()) {
            candidates = filterByAttributes(candidates, filter);
        }
        if (candidates != null && candidates.isEmpty()) {
            return LookbackRanking.none();
        }

        Map<Long, SampleTotal> totals = totalsByUser(countSamples(criteria.period(), candidates));
        // 조건 필터 결과는 이미 ACTIVE 만이다. 조건이 없으면 탈퇴·파기 사용자를 순위 매기기 전에 빼야
        // 순위에 구멍이 나지 않고 total 이 맞는다(10.1 ⑥).
        Set<Long> ranked = filter.isEmpty() ? activeAmong(totals.keySet()) : totals.keySet();

        List<LookbackEntry> unranked = totals.entrySet().stream()
                .filter(total -> ranked.contains(total.getKey()))
                .map(total -> new LookbackEntry(0, total.getKey(), total.getValue().ratingOrNull(),
                        total.getValue().sampleCount()))
                .toList();
        return new LookbackRanking(Ranking.rank(unranked, LookbackEntry::userId, LookbackEntry::rating).stream()
                .map(rankedEntry -> new LookbackEntry(rankedEntry.rank(), rankedEntry.item().userId(),
                        rankedEntry.item().rating(), rankedEntry.item().sampleCount()))
                .toList());
    }

    /** 범위 모집단이 크면 조건 조회에도 {@code IN} 을 넘기지 않고 전체 조건 결과와 Java 에서 교집합을 낸다. */
    private Set<Long> filterByAttributes(Set<Long> scopeUserIds, UserAttributeFilter filter) {
        if (scopeUserIds == null || scopeUserIds.size() <= maxInClauseSize) {
            return userApi.filterUserIdsByAttributes(scopeUserIds, filter);
        }
        return userApi.filterUserIdsByAttributes(null, filter).stream()
                .filter(scopeUserIds::contains)
                .collect(Collectors.toSet());
    }

    private List<UserDifficultyCountRow> countSamples(ClimbDateWindow period, Set<Long> candidates) {
        if (candidates == null) {
            return lookbackQueryRepository.countSamplesByUserAndDifficulty(period, null);
        }
        if (candidates.size() <= maxInClauseSize) {
            return lookbackQueryRepository.countSamplesByUserAndDifficulty(period, candidates);
        }
        return lookbackQueryRepository.countSamplesByUserAndDifficulty(period, null).stream()
                .filter(row -> candidates.contains(row.userId()))
                .toList();
    }

    /** 통합 난이도에 매핑되지 않은 난이도의 표본은 {@code score_value} 가 없어 버린다(10.1 ①). */
    private Map<Long, SampleTotal> totalsByUser(List<UserDifficultyCountRow> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, Optional<StandardDifficultyInfo>> standards = standardDifficultyApi.getStandardDifficulties(
                rows.stream().map(UserDifficultyCountRow::gymDifficultyId).distinct().toList());
        Map<Long, SampleTotal> totals = new HashMap<>();
        for (UserDifficultyCountRow row : rows) {
            standards.getOrDefault(row.gymDifficultyId(), Optional.empty()).ifPresent(standard ->
                    totals.merge(row.userId(), SampleTotal.of(standard.scoreValue(), row.sampleCount()),
                            SampleTotal::plus));
        }
        return totals;
    }

    private Set<Long> activeAmong(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Set.of();
        }
        return userApi.getActiveUserIds(userIds);
    }
}
