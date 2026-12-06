package com.limbing.limbing.rank.internal.lookback.service;

import java.math.BigDecimal;

import com.limbing.limbing.rank.internal.lookback.dto.LookbackExcludedReason;
import com.limbing.limbing.rank.internal.support.RankRatingResponse;

/** [INTERNAL] 한 필터에서 나의 위치. 순위에 없어도 기간 레이팅은 보여 준다. */
record LookbackStanding(Long rank, LookbackExcludedReason excludedReason, BigDecimal rating, int sampleCount) {

    RankRatingResponse ratingResponse() {
        return RankRatingResponse.uncapped(rating, sampleCount);
    }
}
