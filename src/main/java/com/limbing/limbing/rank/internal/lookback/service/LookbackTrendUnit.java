package com.limbing.limbing.rank.internal.lookback.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;

/**
 * [INTERNAL] 점수 추이의 구간 단위 (RANK-004 ⑦). 구간을 그 구간의 첫날로 대표시킨다.
 * 주는 ISO 8601 월요일 시작이다(HISTORY-004 ⑩).
 */
enum LookbackTrendUnit {

    DAY(date -> date, date -> date.minusDays(1), LocalDate::toString),
    WEEK(date -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), date -> date.minusWeeks(1),
            LocalDate::toString),
    MONTH(date -> date.withDayOfMonth(1), date -> date.minusMonths(1), date -> YearMonth.from(date).toString()),
    YEAR(date -> date.withDayOfYear(1), date -> date.minusYears(1), date -> String.valueOf(date.getYear()));

    /** 명세에 기본 단위가 없다. 기간 옵션(전체·올해·월)을 모두 무난하게 보여 주는 월 단위로 둔다. */
    static final LookbackTrendUnit DEFAULT = MONTH;

    private final UnaryOperator<LocalDate> truncate;
    private final UnaryOperator<LocalDate> previous;
    private final Function<LocalDate, String> label;

    LookbackTrendUnit(UnaryOperator<LocalDate> truncate, UnaryOperator<LocalDate> previous,
            Function<LocalDate, String> label) {
        this.truncate = truncate;
        this.previous = previous;
        this.label = label;
    }

    static LookbackTrendUnit parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
    }

    LocalDate bucketOf(LocalDate date) {
        return truncate.apply(date);
    }

    LocalDate previousBucket(LocalDate bucket) {
        return previous.apply(bucket);
    }

    String labelOf(LocalDate bucket) {
        return label.apply(bucket);
    }
}
