package com.limbing.limbing.rank.internal.rating.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;

/**
 * [INTERNAL] 레이팅 공식의 상수와 계산 (USER-003 ⑱ⓐ, HISTORY-004 D33·D35).
 *
 * <pre>
 *   레이팅 = ( Σ(상위 200개 score_value)  +  2000 × (1 − 0.99ⁿ) ) ÷ 20
 * </pre>
 *
 * <p>[감쇠 0.99·계수 2000 의 근거] 구 공식은 {@code 1600 × (1 − 0.97ⁿ)} 이었다. 0.97 은 n≈23 에서
 * 반감하고 n≈100 에서 사실상 포화해 2 항이 초심자 램프로만 기능했고, 완등이 200 개를 넘겨도 보너스가
 * 0.2 점밖에 오르지 않아 "많이 할수록 오른다"가 성립하지 않았다. 0.99 는 반감점이 n≈69 로 밀려
 * 200~500 구간에서 개수 보상이 실제로 붙는다. 다만 밑만 올리면 곡선이 아래로 눌려 전 구간이
 * 하향되므로 계수를 함께 올린다.
 *
 * <p>[계수가 2000 인 이유 — 이 값은 상한이다] 2 항은 난이도와 무관하게 전 구간에 같은 양을 얹으므로
 * 키울수록 난이도 축이 희석된다. {@code V2×100} 과 {@code V6×30} 의 우열이 뒤집히지 않는 계수
 * 최대값이 약 2007 이고, 넘기면 쉬운 문제를 많이 푼 쪽이 이겨 레이팅이 볼륨 지표와 구분되지 않는다
 * (V49 가 비선형 점수를 심은 목적과 정면으로 어긋난다).
 *
 * <p>여기서의 {@code DECAY} 는 공식 안의 지수 감쇠를 가리키며, 6 개월 창 밖으로 밀려나 저장값이
 * 어긋나는 {@code stale} 과는 다른 개념이다.
 */
public final class RatingFormula {

    public static final int WINDOW_MONTHS = 6;

    /** 사용자를 특정하기 전의 후보 탐색 쿼리용 창 기준 시간대. 사용자별 계산(RatingCalculator)은
     * UserApi 의 사용자 시간대를 쓰고, 후보 탐색은 여유폭(넓힌 창·lookback)으로 시간대 편차를
     * 흡수하므로 JVM 기본 TZ(-Duser.timezone=UTC) 대신 서비스 기준 시간대를 고정한다. */
    public static final ZoneId WINDOW_ZONE = ZoneId.of("Asia/Seoul");

    /** 1 항(본점수)에만 걸리는 절단이다. 2 항의 지수 n 은 창 전체를 본다. */
    public static final int MAX_SAMPLE_SIZE = 200;

    private static final BigDecimal VOLUME_COEFFICIENT = BigDecimal.valueOf(2000);
    private static final double VOLUME_DECAY_BASE = 0.99;
    private static final BigDecimal DISPLAY_DIVISOR = BigDecimal.valueOf(20);
    private static final int DISPLAY_SCALE = 1;

    private RatingFormula() {
    }

    /**
     * @param topScoreSum          상위 {@link #MAX_SAMPLE_SIZE} 개 {@code score_value} 의 합
     * @param completedRecordCount 창 안의 영상 있는 완등 기록 수. <b>200 상한이 없다</b>
     */
    public static BigDecimal calculate(long topScoreSum, int completedRecordCount) {
        BigDecimal volumeBonus = VOLUME_COEFFICIENT.multiply(
                BigDecimal.ONE.subtract(BigDecimal.valueOf(Math.pow(VOLUME_DECAY_BASE, completedRecordCount))));
        return BigDecimal.valueOf(topScoreSum)
                .add(volumeBonus)
                .divide(DISPLAY_DIVISOR, DISPLAY_SCALE, RoundingMode.HALF_UP);
    }
}
