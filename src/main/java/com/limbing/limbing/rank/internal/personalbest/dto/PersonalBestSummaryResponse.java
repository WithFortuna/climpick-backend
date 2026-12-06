package com.limbing.limbing.rank.internal.personalbest.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "선택한 난이도 최고 기록 요약. 전체면 기간 내 최고 난이도, 특정 난이도면 그 난이도")
public record PersonalBestSummaryResponse(

        @Schema(description = "난이도. 칩과 같은 축이다")
        PersonalBestDifficultyResponse difficulty,

        @Schema(description = "기간 내 이 난이도의 영상 완등 수", example = "2")
        long completedCount
) {
}
