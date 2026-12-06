package com.limbing.limbing.rank.internal.personalbest.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] Personal Best 조회 요청 (RANK-006). */
@Schema(description = "Personal Best 조회 요청")
public record PersonalBestRequest(

        @Schema(description = "암장 ID. 세그먼트 보드와 같은 선택을 단말이 넘긴다. 생략하면 전체 암장", example = "3")
        Long gymId,

        @Schema(description = "기간. 생략하면 MONTH", example = "MONTH", allowableValues = {"YEAR", "MONTH"})
        String period,

        @Schema(description = "연도. 생략하면 내 timezone 의 올해. 올해 이후는 400 RANK_FUTURE_PERIOD", example = "2026")
        Integer year,

        @Schema(description = "period=MONTH 일 때 월 1~12. year·month 를 모두 생략하면 이번 달이고 하나만 주면 400. "
                + "이번 달 이후는 400 RANK_FUTURE_PERIOD", example = "9")
        Integer month,

        @Schema(description = "암장을 골랐을 때의 난이도 칩(그 암장 자체 난이도 ID). 생략하면 전체. 그 암장의 확정된 난이도가 "
                + "아니거나 gymId 없이 주면 400 RANK_INVALID_FILTER", example = "7")
        Long gymDifficultyId,

        @Schema(description = "전체 암장일 때의 난이도 칩(통합 난이도 ID). 생략하면 전체. 없는 통합 난이도이거나 gymId 와 "
                + "함께 주면 400 RANK_INVALID_FILTER", example = "6")
        Long standardDifficultyId,

        @Schema(description = "이전 응답의 nextCursor. 생략하면 첫 페이지")
        String cursor
) {
}
