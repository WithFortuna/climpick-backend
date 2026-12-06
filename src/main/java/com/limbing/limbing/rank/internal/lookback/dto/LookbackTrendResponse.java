package com.limbing.limbing.rank.internal.lookback.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 점수 추이 (RANK-004 ⑦). */
@Schema(description = "점수 추이. 첫 표본 구간부터 마지막 표본 구간까지 빈 구간 없이 잇는다")
public record LookbackTrendResponse(
        @Schema(description = "구간 단위", example = "WEEK", allowableValues = {"DAY", "WEEK", "MONTH", "YEAR"})
        String unit,
        @Schema(description = "오래된 순 구간. 표본이 없으면 빈 배열")
        List<LookbackTrendBucketResponse> buckets,
        @Schema(description = "구간이 366개를 넘어 최근 366개만 담았는지", example = "false")
        boolean truncated
) {
}
