package com.limbing.limbing.rank.internal.lookback.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackTrendBucketResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackTrendResponse;

@DisplayName("톺아보기 점수 추이 구간")
class LookbackTrendTest {

    @Test
    @DisplayName("주 단위는 ISO 월요일로 묶고 빈 주를 0으로 잇는다")
    void shouldGroupByIsoMondayAndFillGaps_whenUnitIsWeek() {
        // given
        Map<LocalDate, Long> scoreByDate = new LinkedHashMap<>();
        scoreByDate.put(LocalDate.parse("2026-08-02"), 400L); // 일요일 → 7/27 주
        scoreByDate.put(LocalDate.parse("2026-08-03"), 500L); // 월요일 → 8/3 주
        scoreByDate.put(LocalDate.parse("2026-08-09"), 100L); // 일요일 → 8/3 주
        scoreByDate.put(LocalDate.parse("2026-08-17"), 600L); // 월요일 → 8/17 주

        // when
        LookbackTrendResponse trend = LookbackTrend.build(LookbackTrendUnit.WEEK, scoreByDate);

        // then
        assertThat(trend.unit()).isEqualTo("WEEK");
        assertThat(trend.truncated()).isFalse();
        assertThat(trend.buckets()).containsExactly(
                new LookbackTrendBucketResponse("2026-07-27", 400),
                new LookbackTrendBucketResponse("2026-08-03", 600),
                new LookbackTrendBucketResponse("2026-08-10", 0),
                new LookbackTrendBucketResponse("2026-08-17", 600));
    }

    @Test
    @DisplayName("월·년 단위 라벨은 yyyy-MM, yyyy 이다")
    void shouldLabelMonthAndYear_whenUnitIsMonthOrYear() {
        // given
        Map<LocalDate, Long> scoreByDate = Map.of(
                LocalDate.parse("2025-12-31"), 300L,
                LocalDate.parse("2026-02-01"), 200L);

        // when
        LookbackTrendResponse monthly = LookbackTrend.build(LookbackTrendUnit.MONTH, scoreByDate);
        LookbackTrendResponse yearly = LookbackTrend.build(LookbackTrendUnit.YEAR, scoreByDate);

        // then
        assertThat(monthly.buckets()).containsExactly(
                new LookbackTrendBucketResponse("2025-12", 300),
                new LookbackTrendBucketResponse("2026-01", 0),
                new LookbackTrendBucketResponse("2026-02", 200));
        assertThat(yearly.buckets()).containsExactly(
                new LookbackTrendBucketResponse("2025", 300),
                new LookbackTrendBucketResponse("2026", 200));
    }

    @Test
    @DisplayName("구간이 366개를 넘으면 최근 366개만 남기고 잘렸음을 표시한다")
    void shouldKeepMostRecentBucketsAndFlagTruncated_whenBucketsExceedLimit() {
        // given
        LocalDate first = LocalDate.parse("2025-01-01");
        LocalDate last = first.plusDays(400);
        Map<LocalDate, Long> scoreByDate = Map.of(first, 100L, first.plusDays(35), 200L, last, 300L);

        // when
        LookbackTrendResponse trend = LookbackTrend.build(LookbackTrendUnit.DAY, scoreByDate);

        // then
        assertThat(trend.truncated()).isTrue();
        assertThat(trend.buckets()).hasSize(LookbackTrend.MAX_BUCKETS);
        assertThat(trend.buckets().getFirst())
                .isEqualTo(new LookbackTrendBucketResponse(last.minusDays(365).toString(), 200));
        assertThat(trend.buckets().getLast()).isEqualTo(new LookbackTrendBucketResponse(last.toString(), 300));
        assertThat(trend.buckets().stream().mapToLong(LookbackTrendBucketResponse::scoreSum).sum()).isEqualTo(500);
    }

    @Test
    @DisplayName("구간이 정확히 366개면 잘리지 않는다")
    void shouldNotFlagTruncated_whenBucketsExactlyFillLimit() {
        // given
        LocalDate first = LocalDate.parse("2025-01-01");
        Map<LocalDate, Long> scoreByDate = Map.of(first, 100L, first.plusDays(365), 300L);

        // when
        LookbackTrendResponse trend = LookbackTrend.build(LookbackTrendUnit.DAY, scoreByDate);

        // then
        assertThat(trend.truncated()).isFalse();
        assertThat(trend.buckets()).hasSize(366);
        assertThat(trend.buckets().getFirst().label()).isEqualTo("2025-01-01");
    }

    @Test
    @DisplayName("표본이 없으면 빈 구간 목록이다")
    void shouldReturnEmptyBuckets_whenNoSamples() {
        // when
        LookbackTrendResponse trend = LookbackTrend.build(LookbackTrendUnit.DAY, Map.of());

        // then
        assertThat(trend.buckets()).isEmpty();
        assertThat(trend.truncated()).isFalse();
    }

    @Test
    @DisplayName("단위를 생략하면 월 단위이고 모르는 단위는 필터 오류다")
    void shouldDefaultToMonthAndRejectUnknown_whenParsingUnit() {
        // when & then
        assertThat(LookbackTrendUnit.parse(null)).isEqualTo(LookbackTrendUnit.MONTH);
        assertThat(LookbackTrendUnit.parse("week")).isEqualTo(LookbackTrendUnit.WEEK);
        assertThatThrownBy(() -> LookbackTrendUnit.parse("HOUR"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Unknown or inconsistent rank filter");
    }
}
