package com.limbing.limbing.rank.internal.lookback.service;

import java.math.BigDecimal;

import com.limbing.limbing.rank.internal.support.RankedUser;

/** [INTERNAL] 순위가 매겨진 톺아보기 모집단의 한 사람. 캐시에 그대로 실리므로 public 이다. */
public record LookbackEntry(long rank, Long userId, BigDecimal rating, int sampleCount) {

    RankedUser toRankedUser() {
        return new RankedUser(rank, userId, rating, sampleCount);
    }
}
