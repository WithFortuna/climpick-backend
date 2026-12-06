package com.limbing.limbing.rank.internal.segment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "세그먼트 보드 암장")
public record SegmentGymResponse(

        @Schema(description = "암장 ID", example = "12")
        Long gymId,

        @Schema(description = "암장 이름", example = "더클라임 강남")
        String name
) {
}
