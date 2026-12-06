package com.limbing.limbing.rank.internal.util;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;

/**
 * [INTERNAL] 랭크 보드의 {@code climb_date} 창. 하한 포함·상한 미포함이고 null 이면 그쪽이 열려 있다.
 *
 * <p>창은 {@code climb_date}(기록이 만들어진 지역의 날짜)의 달력 범위라 같은 연·월이면 누가 봐도 같은 모집단이다.
 * "오늘"은 요청한 사용자의 timezone 으로 정하고, 그 오늘로는 어느 연·월을 볼지와 미래 기간 판정만 한다(convention 10).
 * 연·월 창은 "~ 지금" 대신 그 달(해)의 끝까지 연다. 보는 사람보다 앞선 지역의 오늘 기록은 보는 사람에게 내일이라,
 * 오늘에서 자르면 그 기록이 하루 동안 빠진다.
 *
 * <p>오늘 날짜를 인자로 받는다 — Clock 빈 없이 월 경계를 단위 테스트로 고정하기 위해서다.
 */
public record ClimbDateWindow(RankPeriodType type, LocalDate startInclusive, LocalDate endExclusive) {

    public static ClimbDateWindow all() {
        return new ClimbDateWindow(RankPeriodType.ALL, null, null);
    }

    public static ClimbDateWindow currentYear(LocalDate today) {
        Year year = Year.from(today);
        return new ClimbDateWindow(RankPeriodType.YEAR, year.atDay(1), year.plusYears(1).atDay(1));
    }

    public static ClimbDateWindow currentMonth(LocalDate today) {
        return month(YearMonth.from(today), today);
    }

    /** 요청 파라미터의 연·월. 빠졌거나 달력에 없는 값이면 {@code RANK_INVALID_FILTER} 다. */
    public static ClimbDateWindow month(Integer year, Integer month, LocalDate today) {
        if (year == null || month == null || month < 1 || month > 12 || year < Year.MIN_VALUE
                || year > Year.MAX_VALUE) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
        return month(YearMonth.of(year, month), today);
    }

    /** 이번 달은 진행 중인 달로 허용하고, 그 뒤의 달은 {@code RANK_FUTURE_PERIOD} 로 거부한다. */
    public static ClimbDateWindow month(YearMonth month, LocalDate today) {
        if (isFutureMonth(month, today)) {
            throw new BusinessException(RankErrorType.RANK_FUTURE_PERIOD);
        }
        return new ClimbDateWindow(RankPeriodType.MONTH, month.atDay(1), month.plusMonths(1).atDay(1));
    }

    /** 지난 해와 올해를 허용하고 그 뒤의 해는 {@code RANK_FUTURE_PERIOD} 로 거부한다. */
    public static ClimbDateWindow year(int year, LocalDate today) {
        if (year < Year.MIN_VALUE || year > Year.MAX_VALUE) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
        if (year > today.getYear()) {
            throw new BusinessException(RankErrorType.RANK_FUTURE_PERIOD);
        }
        Year target = Year.of(year);
        return new ClimbDateWindow(RankPeriodType.YEAR, target.atDay(1), target.plusYears(1).atDay(1));
    }

    public static boolean isFutureMonth(YearMonth month, LocalDate today) {
        return month.isAfter(YearMonth.from(today));
    }

    public boolean contains(LocalDate date) {
        return (startInclusive == null || !date.isBefore(startInclusive))
                && (endExclusive == null || date.isBefore(endExclusive));
    }
}
