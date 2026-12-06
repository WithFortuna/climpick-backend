package com.limbing.limbing.record.internal.dto;

import java.time.LocalDate;

/**
 * [INTERNAL] 크루 주간 리포트용 고유 (유저, 암장, 등반일) 방문 조합 프로젝션.
 */
public interface GymVisitRow {

    Long getUserId();

    Long getGymId();

    LocalDate getClimbDate();
}
