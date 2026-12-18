package com.limbing.limbing.rank.internal.segment.service.common;

import java.util.List;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] KOG 순위와 Champion 칩이 같이 쓰는 완등 집계의 캐시. 따로 캐시해 두면 메인처럼 두 보드가 한 요청에서
 * 모두 캐시 미스여도 집계 쿼리는 한 번이다.
 *
 * <p>[트랜잭션을 열지 않는다] 캐시(Redis)는 트랜잭션 밖에서 다루고, DB 읽기는 캐시 미스일 때
 * {@link DifficultyCompletionReader} 의 짧은 트랜잭션으로 일어난다. 둘을 한 클래스에 두면 캐시 미스 때의 호출이
 * 자기 호출이라 트랜잭션 프록시를 타지 않는다.
 */
@Component
@RequiredArgsConstructor
public class DifficultyCompletionLoader {

    private static final String COMPLETIONS = "segment-completions";

    private final RankCacheAdapter rankCacheAdapter;
    private final DifficultyCompletionReader difficultyCompletionReader;

    public List<UserDifficultyCompletionRow> completions(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                        RankCacheAdapter.key(COMPLETIONS, gymId, period, window.startInclusive()),
                        DifficultyCompletions.class,
                        () -> new DifficultyCompletions(difficultyCompletionReader.read(gymId, window)))
                .rows();
    }
}
