package com.limbing.limbing.rank.internal.segment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "표본 중 가장 높은 통합 난이도")
public record KogHighestDifficultyResponse(

        @Schema(description = "통합 난이도 ID", example = "6")
        Long standardDifficultyId,

        @Schema(description = "통합 난이도 이름", example = "V5")
        String name
) {
}
