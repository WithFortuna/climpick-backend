package com.limbing.limbing.rank.internal.segment.dto;

import com.limbing.limbing.rank.internal.segment.service.champion.ChampionAxis;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Champion 난이도(암장 자체 난이도). 표기 규칙은 홈짐 카드(USER-008)와 같다")
public record ChampionDifficultyResponse(

        @Schema(description = "암장 난이도 ID", example = "7")
        Long gymDifficultyId,

        @Schema(description = "난이도 이름 관리 방식", example = "COLOR", allowableValues = {"COLOR", "LABEL"})
        String type,

        @Schema(description = "난이도 이름. 색 난이도가 아직 검수되지 않아 색 코드가 없으면 null", nullable = true,
                example = "RED")
        String name,

        @Schema(description = "난이도 색. LABEL 난이도면 null", nullable = true, example = "#FF0000")
        String hexCode,

        @Schema(description = "암장이 정한 정렬 순서. 높을수록 어렵다", example = "3")
        int sortOrder
) {

    public static ChampionDifficultyResponse from(ChampionAxis.Difficulty difficulty) {
        return new ChampionDifficultyResponse(
                difficulty.gymDifficultyId(),
                difficulty.type(),
                difficulty.name(),
                difficulty.hexCode(),
                difficulty.sortOrder());
    }
}
