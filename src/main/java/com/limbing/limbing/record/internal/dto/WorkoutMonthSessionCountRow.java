package com.limbing.limbing.record.internal.dto;

import java.time.YearMonth;

/** [INTERNAL] 세션이 있는 달과 그 달 세션 수 프로젝션. */
public interface WorkoutMonthSessionCountRow {

    int getClimbYear();

    int getClimbMonth();

    long getSessionCount();

    default YearMonth yearMonth() {
        return YearMonth.of(getClimbYear(), getClimbMonth());
    }
}
