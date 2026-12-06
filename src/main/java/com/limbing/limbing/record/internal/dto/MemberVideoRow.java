package com.limbing.limbing.record.internal.dto;

import java.time.Instant;

/**
 * [INTERNAL] 유저별 최신 기록(영상) 조회용 네이티브 쿼리 프로젝션.
 */
public interface MemberVideoRow {

    Long getRecordId();

    Long getUserId();

    Long getGymId();

    String getVideoUrl();

    String getThumbnailUrl();

    String getClimbResult();

    Integer getViews();

    Instant getCreatedAt();
}
