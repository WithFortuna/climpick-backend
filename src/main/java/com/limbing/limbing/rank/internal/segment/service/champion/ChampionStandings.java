package com.limbing.limbing.rank.internal.segment.service.champion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentStanding;

/** [INTERNAL] Champion 한 난이도의 전체 순위 (RANK-005 ⑦). */
public record ChampionStandings(List<ChampionStanding> standings) {

    /** @param score 완등 건수. 커서·순위 규칙을 다른 보드와 같게 쓰려고 {@link BigDecimal} 로 둔다 */
    public record ChampionStanding(
            long rank,
            Long userId,
            BigDecimal score,
            LocalDate lastClimbDate
    ) implements SegmentStanding {
    }
}
