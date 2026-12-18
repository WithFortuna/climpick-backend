package com.limbing.limbing.rank.internal.segment.service.kog;

import java.math.BigDecimal;
import java.util.List;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentStanding;

/**
 * [INTERNAL] KOG 전체 순위 (RANK-005 ⑤). {@code available=false} 면 통합 난이도 미매핑 암장이라 순위가 없다.
 *
 * @param standings 순위순. 동순위는 {@code userId ASC}
 */
public record KogStandings(boolean available, List<KogStanding> standings) {

    public static KogStandings unavailable() {
        return new KogStandings(false, List.of());
    }

    /**
     * @param score                         암장 × 기간 창의 레이팅
     * @param sampleCount                   레이팅 표본 수 {@code n}(통합 난이도에 매핑된 영상 있는 완등)
     * @param completedCount                이 암장·기간의 영상 있는 완등 전부(미매핑·난이도 미입력 포함)
     * @param highestStandardDifficultyId   표본 중 가장 높은 통합 난이도
     */
    public record KogStanding(
            long rank,
            Long userId,
            BigDecimal score,
            int sampleCount,
            long completedCount,
            Long highestStandardDifficultyId,
            String highestStandardDifficultyName
    ) implements SegmentStanding {
    }
}
