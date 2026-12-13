package com.limbing.limbing.rank.internal.lookback.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.limbing.limbing.rank.internal.lookback.dto.LookbackMeResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackRequest;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackResponse;
import com.limbing.limbing.rank.internal.support.RankIdentity;
import com.limbing.limbing.rank.internal.support.RankRowAssembler;
import com.limbing.limbing.rank.internal.support.RankRowResponse;
import com.limbing.limbing.rank.internal.util.RankCursor;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 톺아보기 목록 조회 (RANK-004 ⑥).
 *
 * <p>트랜잭션을 열지 않는다 — 순위 캐시(Redis)를 트랜잭션 밖에서 다루기 위해서다. DB 읽기는 협력 객체
 * ({@link LookbackCriteriaResolver}, {@link RankRowAssembler}, {@link LookbackRankingCalculator})가 메서드마다
 * 읽기 전용 트랜잭션으로 한다.
 */
@Service
@RequiredArgsConstructor
public class LookbackRankingQueryService {

    private final LookbackCriteriaResolver lookbackCriteriaResolver;
    private final LookbackRankingCache lookbackRankingCache;
    private final LookbackRankingCalculator lookbackRankingCalculator;
    private final RankRowAssembler rankRowAssembler;

    public LookbackResponse getRanking(Long viewerId, LookbackRequest request) {
        LookbackCriteria criteria = lookbackCriteriaResolver.resolve(viewerId, request);
        LookbackRanking ranking = lookbackRankingCache.rankingOf(criteria);

        RankCursor cursor = RankCursor.decode(request.cursor()).orElseGet(RankCursor::first);
        int size = LookbackPageSize.resolve(request.size());
        List<LookbackEntry> window = ranking.entries().stream()
                .filter(entry -> cursor.precedes(entry.rating(), entry.userId()))
                .limit(size + 1L)
                .toList();
        boolean hasNext = window.size() > size;
        List<LookbackEntry> page = hasNext ? window.subList(0, size) : window;
        LookbackEntry last = page.isEmpty() ? null : page.getLast();
        String nextCursor = hasNext ? RankCursor.encode(last.rating(), last.userId()) : null;

        // 신원은 이 페이지 행과 나만 읽는다 — 모집단 전체의 프로필·티어를 읽지 않는다.
        Set<Long> identityIds = new LinkedHashSet<>();
        page.forEach(entry -> identityIds.add(entry.userId()));
        identityIds.add(viewerId);
        Map<Long, RankIdentity> identities = rankRowAssembler.identities(viewerId, identityIds, true);

        List<RankRowResponse> rows = rankRowAssembler.uncappedRatingRows(
                page.stream().map(LookbackEntry::toRankedUser).toList(), identities);
        return new LookbackResponse(me(criteria, ranking, identities.get(viewerId)), rows, nextCursor, hasNext,
                ranking.entries().size(), criteria.summary());
    }

    private LookbackMeResponse me(LookbackCriteria criteria, LookbackRanking ranking, RankIdentity identity) {
        Long viewerId = criteria.viewerId();
        LookbackStanding standing = lookbackRankingCalculator.standingOf(criteria, ranking,
                () -> lookbackRankingCalculator.totalOf(viewerId, criteria.period()));
        if (identity == null) {
            identity = new RankIdentity(viewerId, null, null, null, null, false);
        }
        return new LookbackMeResponse(viewerId, identity.nickname(), identity.profileUrl(), identity.homeGymName(),
                identity.tier(), standing.ratingResponse(), standing.rank(), standing.excludedReason());
    }
}
