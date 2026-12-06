package com.limbing.limbing.rank.internal.util;

import java.time.LocalDate;

/** [INTERNAL] 세그먼트 보드 기간 (RANK-005). 과거로 이동하지 않고 항상 진행 중인 연·월이다. */
public enum SegmentPeriod {
    YEAR,
    MONTH;

    public ClimbDateWindow toClimbDateWindow(LocalDate today) {
        return switch (this) {
            case YEAR -> ClimbDateWindow.currentYear(today);
            case MONTH -> ClimbDateWindow.currentMonth(today);
        };
    }
}
