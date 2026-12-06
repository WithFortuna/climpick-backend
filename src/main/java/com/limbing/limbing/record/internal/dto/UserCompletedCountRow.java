package com.limbing.limbing.record.internal.dto;

import java.time.Instant;

/**
 * [INTERNAL] 크루 주간 리포트용 유저별 완등 집계 프로젝션.
 */
public interface UserCompletedCountRow {

    Long getUserId();

    Long getCompletedCount();

    Instant getLastCompletedAt();
}
