package com.limbing.limbing.rank.internal.segment.service.pacepusher;

import java.math.BigDecimal;
import java.util.List;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentStanding;

/** [INTERNAL] Pace Pusher 전체 순위 (RANK-005 ⑥). */
public record PacePusherStandings(List<PacePusherStanding> standings) {

    /** @param score 방문 항 {@code f(visitDays)} + 완등 항 {@code 10 × completedCount} */
    public record PacePusherStanding(
            long rank,
            Long userId,
            BigDecimal score,
            int visitDays,
            long completedCount
    ) implements SegmentStanding {
    }
}
