package com.limbing.limbing.rank.internal.lookback.service;

import java.math.BigDecimal;

import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;

/** [INTERNAL] 한 사용자의 기간 창 표본 합계. 톺아보기는 상위 200 절단 없이 전부 1항에 넣는다(RANK-004 ①). */
record SampleTotal(long scoreSum, int sampleCount) {

    static final SampleTotal EMPTY = new SampleTotal(0, 0);

    /** 같은 배점({@code score_value})의 표본 {@code count} 건. */
    static SampleTotal of(int score, long count) {
        return new SampleTotal(score * count, Math.toIntExact(count));
    }

    SampleTotal plus(SampleTotal other) {
        return new SampleTotal(scoreSum + other.scoreSum, Math.addExact(sampleCount, other.sampleCount));
    }

    /** 표본이 없으면 레이팅이 없다(언랭크). */
    BigDecimal ratingOrNull() {
        return sampleCount < 1 ? null : RatingFormula.calculate(scoreSum, sampleCount);
    }
}
