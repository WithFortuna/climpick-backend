package com.limbing.limbing.rank.internal.segment.service.pacepusher;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;


import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] Pace Pusher 전체 순위 캐시 (RANK-005 ⑧, 10.1 ⑨). 순위 산출은 {@link PacePusherStandingsRanker} 가 한다.
 *
 * <p>캐시 키에 기간의 시작일을 넣는다 — {@code MONTH} 만 적으면 월말 직전에 만든 순위가 다음 달 첫 10분 동안
 * 새 달의 순위로 나간다.
 *
 * <p>[트랜잭션을 열지 않는다] 캐시 조회·저장(Redis)을 트랜잭션 밖에서 하기 위해서다. DB 읽기는 캐시 미스일 때
 * ranker 의 짧은 트랜잭션으로 일어난다.
 */
@Component
@RequiredArgsConstructor
public class PacePusherStandingsLoader {

    private static final String PACE_PUSHER_BOARD = "segment-pace-pusher";

    private final RankCacheAdapter rankCacheAdapter;
    private final PacePusherStandingsRanker pacePusherStandingsRanker;

    public PacePusherStandings standings(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(PACE_PUSHER_BOARD, gymId, period, window.startInclusive()),
                PacePusherStandings.class,
                () -> pacePusherStandingsRanker.rankPacePusher(gymId, period, window));
    }

    /** 성취 평가용 비캐시 순위 (RANK-008). 이유는 {@code KogStandingsLoader#freshStandings} 와 같다. */
    public PacePusherStandings freshStandings(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return pacePusherStandingsRanker.rankPacePusher(gymId, period, window);
    }
}
