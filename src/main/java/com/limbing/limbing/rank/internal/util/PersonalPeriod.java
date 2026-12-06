package com.limbing.limbing.rank.internal.util;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;

/**
 * [INTERNAL] 개인 뷰(Personal Best RANK-006 · 지도 RANK-007)의 기간. 연간 또는 월간이며 기본은 이번 달이다.
 *
 * <p>오늘은 주인 timezone 의 날짜다(convention 10) — HISTORY-004 통계와 같은 기준이다.
 */
public record PersonalPeriod(RankPeriodType type, int year, Integer month, ClimbDateWindow window) {

    /**
     * 연·월을 생략하면 주인의 오늘이 속한 해·달이다. 월간에서 연·월 중 하나만 주면 {@code RANK_INVALID_FILTER} 다.
     *
     * @param ownerToday 주인 timezone 의 오늘
     */
    public static PersonalPeriod resolve(String period, Integer year, Integer month, LocalDate ownerToday) {
        return switch (parseType(period)) {
            case YEAR -> {
                int targetYear = year == null ? ownerToday.getYear() : year;
                yield new PersonalPeriod(RankPeriodType.YEAR, targetYear, null,
                        ClimbDateWindow.year(targetYear, ownerToday));
            }
            case MONTH -> {
                ClimbDateWindow window = year == null && month == null
                        ? ClimbDateWindow.month(YearMonth.from(ownerToday), ownerToday)
                        : ClimbDateWindow.month(year, month, ownerToday);
                YearMonth target = YearMonth.from(window.startInclusive());
                yield new PersonalPeriod(RankPeriodType.MONTH, target.getYear(), target.getMonthValue(), window);
            }
            case ALL -> throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        };
    }

    /** enum 바인딩에 맡기지 않는다 — 형 변환 실패도 다른 보드 필터 오류와 같은 {@code RANK_INVALID_FILTER} 로 맞춘다. */
    private static RankPeriodType parseType(String period) {
        if (period == null || period.isBlank()) {
            return RankPeriodType.MONTH;
        }
        try {
            return RankPeriodType.valueOf(period.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
    }
}
