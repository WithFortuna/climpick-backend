package com.limbing.limbing.rank.internal.leaderboard.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "반영된 기록 중 가장 높은 통합 난이도")
public record HighestDifficultyResponse(

        @Schema(description = "통합 난이도 ID", example = "7")
        Long standardDifficultyId,

        @Schema(description = "통합 난이도 이름", example = "V6")
        String name
) {
}
