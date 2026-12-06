package com.limbing.limbing.rank.internal.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;

@DisplayName("ClimbDateWindow 단위 테스트")
class ClimbDateWindowTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 9, 26);

    @Test
    @DisplayName("전체 기간은 양쪽이 열려 있다")
    void shouldBeUnbounded_whenAll() {
        // when
        ClimbDateWindow period = ClimbDateWindow.all();

        // then
        assertThat(period.startInclusive()).isNull();
        assertThat(period.endExclusive()).isNull();
        assertThat(period.contains(LocalDate.of(1999, 1, 1))).isTrue();
    }

    @Test
    @DisplayName("올해는 1월 1일부터 다음 해 1월 1일 전까지다")
    void shouldCoverWholeYear_whenCurrentYear() {
        // when
        ClimbDateWindow period = ClimbDateWindow.currentYear(TODAY);

        // then
        assertThat(period.type()).isEqualTo(RankPeriodType.YEAR);
        assertThat(period.startInclusive()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(period.endExclusive()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(period.contains(LocalDate.of(2025, 12, 31))).isFalse();
        assertThat(period.contains(LocalDate.of(2026, 12, 31))).isTrue();
    }

    @Test
    @DisplayName("이번 달은 1일부터 다음 달 1일 전까지이며, UTC 보다 앞선 지역의 내일 날짜 기록도 포함한다")
    void shouldCoverWholeMonth_whenCurrentMonth() {
        // when
        ClimbDateWindow period = ClimbDateWindow.currentMonth(TODAY);

        // then
        assertThat(period.startInclusive()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(period.endExclusive()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(period.contains(TODAY.plusDays(1))).isTrue();
        assertThat(period.contains(LocalDate.of(2026, 8, 31))).isFalse();
        assertThat(period.contains(LocalDate.of(2026, 10, 1))).isFalse();
    }

    @Test
    @DisplayName("지난 달을 고르면 그 달 전체다")
    void shouldCoverGivenMonth_whenPastMonth() {
        // when
        ClimbDateWindow period = ClimbDateWindow.month(2026, 2, TODAY);

        // then
        assertThat(period.type()).isEqualTo(RankPeriodType.MONTH);
        assertThat(period.startInclusive()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(period.endExclusive()).isEqualTo(LocalDate.of(2026, 3, 1));
    }

    @Test
    @DisplayName("미래 월은 거부한다")
    void shouldThrowFuturePeriod_whenMonthInFuture() {
        // when & then
        assertThat(ClimbDateWindow.isFutureMonth(YearMonth.of(2026, 10), TODAY)).isTrue();
        assertThat(ClimbDateWindow.isFutureMonth(YearMonth.of(2026, 9), TODAY)).isFalse();
        assertThatThrownBy(() -> ClimbDateWindow.month(2026, 10, TODAY))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).errorType())
                .isEqualTo(RankErrorType.RANK_FUTURE_PERIOD);
    }

    @Test
    @DisplayName("연·월이 빠졌거나 달력에 없는 월은 잘못된 필터다")
    void shouldThrowInvalidFilter_whenMonthMissingOrInvalid() {
        // when & then
        assertThatThrownBy(() -> ClimbDateWindow.month(2026, null, TODAY))
                .extracting(e -> ((BusinessException) e).errorType())
                .isEqualTo(RankErrorType.RANK_INVALID_FILTER);
        assertThatThrownBy(() -> ClimbDateWindow.month(2026, 13, TODAY))
                .extracting(e -> ((BusinessException) e).errorType())
                .isEqualTo(RankErrorType.RANK_INVALID_FILTER);
    }

    @Test
    @DisplayName("세그먼트 기간은 진행 중인 연·월로 바뀐다")
    void shouldMapToCurrentPeriod_whenSegmentPeriod() {
        // when & then
        assertThat(SegmentPeriod.YEAR.toClimbDateWindow(TODAY)).isEqualTo(ClimbDateWindow.currentYear(TODAY));
        assertThat(SegmentPeriod.MONTH.toClimbDateWindow(TODAY)).isEqualTo(ClimbDateWindow.currentMonth(TODAY));
    }
}
