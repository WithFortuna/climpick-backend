package com.limbing.limbing.rank.internal.lookback.service;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 톺아보기 순위 캐시 (RANK-004 ⑧). 집계는 {@link LookbackRankingCalculator} 가 한다.
 *
 * <p>트랜잭션을 열지 않는다 — 캐시 조회·저장(Redis)을 트랜잭션 밖에서 하기 위해서다. 캐시 미스일 때만 계산기를
 * 부르고, 집계는 계산기의 읽기 전용 트랜잭션 안에서 일어난다.
 */
@Component
@RequiredArgsConstructor
class LookbackRankingCache {

    private final RankCacheAdapter rankCacheAdapter;
    private final LookbackRankingCalculator lookbackRankingCalculator;

    LookbackRanking rankingOf(LookbackCriteria criteria) {
        return rankCacheAdapter.getOrLoad(criteria.cacheKey(), LookbackRanking.class,
                () -> lookbackRankingCalculator.compute(criteria));
    }
}
