package com.limbing.limbing.rank.internal.lookback.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 내 점수 상세의 기록 행. */
@Schema(description = "기간 창 표본 기록 한 건")
public record LookbackRecordResponse(
        @Schema(description = "기록 ID", example = "901")
        Long recordId,
        @Schema(description = "썸네일 URL", nullable = true)
        String thumbnailUrl,
        @Schema(description = "암장 ID", example = "3")
        Long gymId,
        @Schema(description = "암장 이름. 삭제된 암장이면 null", nullable = true)
        String gymName,
        @Schema(description = "암장 난이도 표기. 색 난이도면 색 코드(RED 등)", example = "V4", nullable = true)
        String difficultyName,
        @Schema(description = "등반일", example = "2026-08-14")
        LocalDate climbDate,
        @Schema(description = "이 기록이 더한 배점(score_value)", example = "120")
        int score
) {
}
