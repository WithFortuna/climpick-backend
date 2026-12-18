package com.limbing.limbing.rank.internal.segment.service.kog;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.segment.service.common.DifficultyCompletionLoader;
import com.limbing.limbing.rank.internal.segment.service.common.DifficultyCompletionReader;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] KOG 전체 순위 캐시 (RANK-005 ⑧, 10.1 ⑨). 순위 산출은 {@link KogStandingsRanker} 가 한다.
 *
 * <p>캐시 키에 기간의 시작일을 넣는다 — {@code MONTH} 만 적으면 월말 직전에 만든 순위가 다음 달 첫 10분 동안
 * 새 달의 순위로 나간다.
 *
 * <p>[트랜잭션을 열지 않는다] 캐시 조회·저장(Redis)을 트랜잭션 밖에서 하기 위해서다. DB 읽기는 캐시 미스일 때
 * ranker 의 메서드마다 짧은 트랜잭션으로 일어난다. 완등 집계는 {@link DifficultyCompletionLoader} 의 캐시를 먼저
 * 거쳐 꺼내고, 그 행을 ranker 에 넘긴다.
 */
@Component
@RequiredArgsConstructor
public class KogStandingsLoader {

    private static final String KOG_BOARD = "segment-kog";

    private final RankCacheAdapter rankCacheAdapter;
    private final KogStandingsRanker kogStandingsRanker;
    private final DifficultyCompletionLoader difficultyCompletionLoader;
    private final DifficultyCompletionReader difficultyCompletionReader;

    public KogStandings standings(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(KOG_BOARD, gymId, period, window.startInclusive()),
                KogStandings.class,
                () -> compute(gymId, period, window));
    }

    /**
     * 성취 평가용 비캐시 순위 (RANK-008). 캐시는 10분 TTL 이라 방금 공개한 기록이 빠진 순위를 읽게 되고,
     * 그 순위로 TOP3 플래그를 쓰면 진입을 놓치거나 밀려나지 않은 사람을 내린다. 평가 트랜잭션 안에서 불린다.
     */
    public KogStandings freshStandings(Long gymId, ClimbDateWindow window) {
        if (!kogStandingsRanker.hasMappedDifficulty(gymId)) {
            return KogStandings.unavailable();
        }
        return kogStandingsRanker.rankKog(difficultyCompletionReader.read(gymId, window));
    }

    private KogStandings compute(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        if (!kogStandingsRanker.hasMappedDifficulty(gymId)) {
            return KogStandings.unavailable();
        }
        return kogStandingsRanker.rankKog(difficultyCompletionLoader.completions(gymId, period, window));
    }
}
