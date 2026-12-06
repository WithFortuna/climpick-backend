package com.limbing.limbing.record.internal.dto;

import java.time.LocalDate;

/** [INTERNAL] 세션 등반일별 집계 수 프로젝션. */
public interface WorkoutClimbDateCountRow {

    LocalDate getClimbDate();

    long getCount();
}
