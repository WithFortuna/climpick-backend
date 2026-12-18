package com.limbing.limbing.rank.internal.segment.service.champion;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.limbing.limbing.rank.internal.segment.service.champion.ChampionStandings.ChampionStanding;
import com.limbing.limbing.rank.internal.segment.service.common.BoardEntry;

/** [INTERNAL] 한 난이도 안에서 한 사용자의 Champion 집계. 완등 수가 곧 점수다. */
record ChampionEntry(Long userId, long completedCount, LocalDate lastClimbDate)
        implements BoardEntry<ChampionStanding> {

    @Override
    public BigDecimal score() {
        return BigDecimal.valueOf(completedCount);
    }

    @Override
    public ChampionStanding toStanding(long rank) {
        return new ChampionStanding(rank, userId, score(), lastClimbDate);
    }
}
