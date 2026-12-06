package com.limbing.limbing.rank.internal.lookback.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 점수 추이 한 구간. */
@Schema(description = "점수 추이 한 구간")
public record LookbackTrendBucketResponse(
        @Schema(description = "구간 라벨. DAY=ISO 날짜, WEEK=그 주 월요일 ISO 날짜, MONTH=yyyy-MM, YEAR=yyyy",
                example = "2026-08-03")
        String label,
        @Schema(description = "구간 안 표본의 배점(score_value) 합. 레이팅(÷20)과 스케일이 다르다", example = "1840")
        long scoreSum
) {
}
