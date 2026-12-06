package com.limbing.limbing.rank.internal.lookback.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 기간 창 표본 중 가장 높은 통합 난이도. */
@Schema(description = "기간 창 표본 중 가장 높은 통합 난이도")
public record LookbackHighestDifficultyResponse(
        @Schema(description = "통합 난이도 ID", example = "7")
        Long standardDifficultyId,
        @Schema(description = "통합 난이도 이름", example = "V6")
        String name
) {
}
