package com.limbing.limbing.rank.internal.tier;

import java.math.BigDecimal;

import com.limbing.limbing.user.Tier;

/**
 * [DOMAIN] 디비전을 무시한 티어 구간 {@code [floor, nextTierFloor)}. 양 끝의 null 은 열린 구간이다.
 */
public record TierBand(Tier tier, BigDecimal floor, BigDecimal nextTierFloor) {
}
