package com.limbing.limbing.rank.internal.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;

import com.limbing.limbing.rank.internal.config.PacePusherProperties;

/**
 * [INTERNAL] Pace Pusher 점수 표 (RANK-005 ⑥).
 *
 * <p>방문 항 {@code k × ln(1 + v / c0)} 를 기동 시 {@code v = 0..366} 전부 미리 계산해 둔다. 조회마다
 * 로그를 다시 계산하면 부동소수 오차가 요청마다 같은 값으로 떨어진다는 보장을 코드 경로에 기대게 되는데,
 * 표로 고정하면 같은 방문 일수는 언제나 같은 점수다 — 동점(10.1 ②) 판정이 표의 값으로 정해진다.
 * 반올림은 레이팅과 같은 scale 1, HALF_UP 이다.
 */
public final class PacePusherScoreTable {

    /** 윤년 한 해의 일수. 한 기간 안의 방문 일수는 이를 넘을 수 없다. */
    public static final int MAX_VISIT_DAYS = 366;

    private static final int SCALE = 1;

    private final Map<SegmentPeriod, BigDecimal[]> visitScores;
    private final BigDecimal completionPoint;

    private PacePusherScoreTable(Map<SegmentPeriod, BigDecimal[]> visitScores, int completionPoint) {
        this.visitScores = visitScores;
        this.completionPoint = BigDecimal.valueOf(completionPoint);
    }

    public static PacePusherScoreTable from(PacePusherProperties properties) {
        Map<SegmentPeriod, BigDecimal[]> visitScores = new EnumMap<>(SegmentPeriod.class);
        visitScores.put(SegmentPeriod.MONTH, precompute(properties.monthly()));
        visitScores.put(SegmentPeriod.YEAR, precompute(properties.yearly()));
        return new PacePusherScoreTable(visitScores, properties.completionPoint());
    }

    public BigDecimal visitScore(SegmentPeriod period, int visitDays) {
        if (visitDays < 0 || visitDays > MAX_VISIT_DAYS) {
            throw new IllegalArgumentException("visitDays must be between 0 and " + MAX_VISIT_DAYS + ": " + visitDays);
        }
        return visitScores.get(period)[visitDays];
    }

    /** {@code f(v) + completionPoint × c}. 완등 항은 정수라 더해도 scale 1 이 유지된다. */
    public BigDecimal score(SegmentPeriod period, int visitDays, long completedCount) {
        if (completedCount < 0) {
            throw new IllegalArgumentException("completedCount must not be negative: " + completedCount);
        }
        return visitScore(period, visitDays)
                .add(completionPoint.multiply(BigDecimal.valueOf(completedCount)))
                .setScale(SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal[] precompute(PacePusherProperties.Curve curve) {
        BigDecimal[] scores = new BigDecimal[MAX_VISIT_DAYS + 1];
        for (int visitDays = 0; visitDays <= MAX_VISIT_DAYS; visitDays++) {
            double raw = calculateVisitScoreFormula(curve, visitDays);
            scores[visitDays] = BigDecimal.valueOf(raw).setScale(SCALE, RoundingMode.HALF_UP);
        }
        return scores;
    }

    private static double calculateVisitScoreFormula(PacePusherProperties.Curve curve, int visitDays) {
        return curve.k() * Math.log1p(visitDays / curve.c0());
    }
}
