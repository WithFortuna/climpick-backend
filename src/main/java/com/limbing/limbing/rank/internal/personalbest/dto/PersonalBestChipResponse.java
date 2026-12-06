package com.limbing.limbing.rank.internal.personalbest.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "난이도 칩. 암장을 고르면 기간 내 영상 완등이 1건 이상인 그 암장의 확정된 난이도, 전체 암장이면 "
        + "기간 내 영상 완등이 1건 이상인 통합 난이도")
public record PersonalBestChipResponse(

        @Schema(description = "암장 난이도 ID. STANDARD 면 null", nullable = true, example = "7")
        Long gymDifficultyId,

        @Schema(description = "통합 난이도 ID. STANDARD 일 때만 있고 나머지는 null", nullable = true, example = "6")
        Long standardDifficultyId,

        @Schema(description = "난이도 종류", example = "COLOR", allowableValues = {"COLOR", "LABEL", "STANDARD"})
        String type,

        @Schema(description = "난이도 이름. 색 난이도가 아직 검수되지 않아 색 코드가 없으면 null", nullable = true,
                example = "RED")
        String name,

        @Schema(description = "난이도 색. LABEL·STANDARD 면 null", nullable = true, example = "#FF0000")
        String hexCode,

        @Schema(description = "정렬 순서. 높을수록 어렵다. 암장 난이도면 암장이 정한 순서, STANDARD 면 통합 난이도 점수",
                example = "3")
        int sortOrder,

        @Schema(description = "기간 내 이 난이도의 영상 완등 수", example = "4")
        long completedCount
) {

    public static PersonalBestChipResponse of(PersonalBestDifficultyResponse difficulty, long completedCount) {
        return new PersonalBestChipResponse(difficulty.gymDifficultyId(), difficulty.standardDifficultyId(),
                difficulty.type(), difficulty.name(), difficulty.hexCode(), difficulty.sortOrder(), completedCount);
    }
}
