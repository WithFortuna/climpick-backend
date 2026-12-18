package com.limbing.limbing.rank.internal.segment.service.champion;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.segment.service.common.DifficultyCompletionLoader;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;


import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] Champion 난이도 축과 난이도별 순위 캐시 (RANK-005 ⑧, 10.1 ⑨). 산출은 {@link ChampionStandingsRanker}
 * 가 한다.
 *
 * <p>캐시 키에 기간의 시작일을 넣는다 — {@code MONTH} 만 적으면 월말 직전에 만든 순위가 다음 달 첫 10분 동안
 * 새 달의 순위로 나간다.
 *
 * <p>[트랜잭션을 열지 않는다] 캐시 조회·저장(Redis)을 트랜잭션 밖에서 하기 위해서다. DB 읽기는 캐시 미스일 때
 * ranker 의 메서드마다 짧은 트랜잭션으로 일어난다. 축은 KOG 와 같은 완등 집계를 {@link DifficultyCompletionLoader}
 * 의 캐시에서 꺼내 ranker 에 넘긴다.
 */
@Component
@RequiredArgsConstructor
public class ChampionStandingsLoader {

    private static final String CHAMPION_AXIS_BOARD = "segment-champion-axis";
    private static final String CHAMPION_BOARD = "segment-champion";

    private final RankCacheAdapter rankCacheAdapter;
    private final ChampionStandingsRanker championStandingsRanker;
    private final DifficultyCompletionLoader difficultyCompletionLoader;

    public ChampionAxis axis(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(CHAMPION_AXIS_BOARD, gymId, period, window.startInclusive()),
                ChampionAxis.class,
                () -> championStandingsRanker.championAxis(gymId,
                        difficultyCompletionLoader.completions(gymId, period, window)));
    }

    public ChampionStandings standings(Long gymId, SegmentPeriod period, ClimbDateWindow window,
            Long gymDifficultyId) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(CHAMPION_BOARD, gymId, period, window.startInclusive(), gymDifficultyId),
                ChampionStandings.class,
                () -> championStandingsRanker.rankChampion(gymId, window, gymDifficultyId));
    }

    /** 성취 평가용 비캐시 순위 (RANK-008). 이유는 {@code KogStandingsLoader#freshStandings} 와 같다. */
    public ChampionStandings freshStandings(Long gymId, ClimbDateWindow window, Long gymDifficultyId) {
        return championStandingsRanker.rankChampion(gymId, window, gymDifficultyId);
    }
}
