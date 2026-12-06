package com.limbing.limbing.rank.internal.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.limbing.limbing.rank.internal.config.PacePusherProperties.Curve;
import com.limbing.limbing.rank.internal.config.PacePusherProperties;

/** RANK-005 ⑥ Pace Pusher. 기대값은 명세의 검증표에서 옮겨 적는다(산식에서 유도하지 않는다). */
@DisplayName("PacePusherScoreTable 단위 테스트")
class PacePusherScoreTableTest {

    private final PacePusherScoreTable table = PacePusherScoreTable.from(
            new PacePusherProperties(new Curve(91.21, 4.4), new Curve(1094.52, 52.8), 10));

    @ParameterizedTest(name = "월간 f({0}) = {1}")
    @CsvSource({"0, 0.0", "1, 18.7", "4, 59.0", "8, 94.5", "12, 120.0", "20, 156.2", "30, 187.6"})
    @DisplayName("월간 방문 점수는 명세의 검증값과 같다")
    void shouldMatchSpec_whenMonthlyVisitScore(int visitDays, String expected) {
        // when
        BigDecimal score = table.visitScore(SegmentPeriod.MONTH, visitDays);

        // then
        assertThat(score).isEqualTo(new BigDecimal(expected));
    }

    @Test
    @DisplayName("연간 방문 점수는 명세의 검증값과 같다")
    void shouldMatchSpec_whenYearlyVisitScore() {
        // when
        BigDecimal score = table.visitScore(SegmentPeriod.YEAR, 144);

        // then
        assertThat(score).isEqualTo(new BigDecimal("1440.0"));
    }

    @Test
    @DisplayName("점수는 방문 점수에 완등 건수 × 10 을 더한 값이다")
    void shouldAddCompletionPoints_whenScored() {
        // when
        BigDecimal score = table.score(SegmentPeriod.MONTH, 12, 7);

        // then
        assertThat(score).isEqualTo(new BigDecimal("190.0"));
    }

    @Test
    @DisplayName("방문 일수가 0~366 을 벗어나면 거부한다")
    void shouldThrow_whenVisitDaysOutOfRange() {
        // when & then
        assertThatThrownBy(() -> table.visitScore(SegmentPeriod.YEAR, 367))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> table.visitScore(SegmentPeriod.MONTH, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("윤년 최대 방문 일수 366 까지 표에 있다")
    void shouldCoverLeapYear_whenVisitDaysIs366() {
        // when
        BigDecimal score = table.visitScore(SegmentPeriod.YEAR, PacePusherScoreTable.MAX_VISIT_DAYS);

        // then
        assertThat(score.scale()).isEqualTo(1);
        assertThat(score).isGreaterThan(table.visitScore(SegmentPeriod.YEAR, 365));
    }
}
