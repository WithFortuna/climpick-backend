package com.limbing.limbing.crew;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "크루 활동 정보. 활동 정보 도입 전에 만들어진 크루는 null")
public record CrewActivityResponse(
        @Schema(description = "주 활동 암장 ID", example = "3")
        Long gymId,

        @Schema(description = "주 활동 암장 이름 (암장을 찾을 수 없으면 null)", example = "더클라임 강남점", nullable = true)
        String gymName,

        @Schema(description = "주 활동 암장의 지역 (암장을 찾을 수 없거나 지역 미등록이면 null)", example = "강남", nullable = true)
        String region,

        @Schema(description = "활동 요일 (MONDAY→SUNDAY 순)", example = "[\"TUESDAY\", \"THURSDAY\", \"SATURDAY\"]")
        List<String> days,

        @Schema(description = "활동 시간대", example = "EVENING", allowableValues = {"MORNING", "AFTERNOON", "EVENING"})
        String timeSlot,

        @Schema(description = "최소 난이도")
        DifficultyResponse minDifficulty,

        @Schema(description = "최대 난이도")
        DifficultyResponse maxDifficulty
) {

    @Schema(description = "통합 난이도")
    public record DifficultyResponse(
            @Schema(description = "통합 난이도 ID", example = "12")
            Long id,

            @Schema(description = "난이도 이름 (조회 불가면 null)", example = "Vb", nullable = true)
            String name
    ) {
    }
}
