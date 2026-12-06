package com.limbing.limbing.rank.internal.support;

import java.math.BigDecimal;

/** [INTERNAL] 순위가 매겨진 모집단의 한 사람. 신원 정보를 입히기 전의 값이다. */
public record RankedUser(long rank, Long userId, BigDecimal score, int sampleCount) {
}
