package com.limbing.limbing.rank.internal.tier;

import java.math.BigDecimal;

import com.limbing.limbing.user.Tier;

/**
 * [DOMAIN] 레이팅 판정 결과 (HISTORY-008).
 *
 * <p>{@code division} 은 3=III, 2=II, 1=I 이고 단일 디비전 티어(MASTER)에서는 null 이다. 그 티어는
 * 위가 없어 {@code nextFloor} 와 {@code pointsToNext} 도 함께 비어 있다.
 */
public record TierRank(
        Tier tier,
        Integer division,
        BigDecimal floor,
        BigDecimal nextFloor,
        BigDecimal pointsToNext
) {
}
