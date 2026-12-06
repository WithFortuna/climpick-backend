package com.limbing.limbing.rank.internal.segment.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Champion 상세 목록")
public record ChampionBoardResponse(

        @Schema(description = "난이도 칩. 기간 내 완등이 1건 이상인 확정된 난이도, sortOrder 오름차순")
        List<ChampionDifficultyResponse> difficulties,

        @Schema(description = "선택된 난이도. 칩이 하나도 없고 요청 난이도도 없으면 null", nullable = true)
        ChampionDifficultyResponse selected,

        @Schema(description = "내 행. 선택 난이도를 완등하지 않았으면 null", nullable = true)
        ChampionRowResponse me,

        List<ChampionRowResponse> rows,

        @Schema(description = "다음 페이지 커서. 마지막 페이지면 null", nullable = true)
        String nextCursor,

        boolean hasNext,

        @Schema(description = "선택 난이도 모집단 인원", example = "23")
        long total
) {
}
