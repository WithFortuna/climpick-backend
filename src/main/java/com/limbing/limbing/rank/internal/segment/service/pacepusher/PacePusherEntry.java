package com.limbing.limbing.rank.internal.segment.service.pacepusher;

import java.math.BigDecimal;

import com.limbing.limbing.rank.internal.segment.service.common.BoardEntry;
import com.limbing.limbing.rank.internal.segment.service.pacepusher.PacePusherStandings.PacePusherStanding;

/** [INTERNAL] 한 사용자의 Pace Pusher 집계. 방문 일수·완등 수는 쿼리가 사용자별로 모아 온다. */
record PacePusherEntry(Long userId, BigDecimal score, int visitDays, long completedCount)
        implements BoardEntry<PacePusherStanding> {

    @Override
    public PacePusherStanding toStanding(long rank) {
        return new PacePusherStanding(rank, userId, score, visitDays, completedCount);
    }
}
