package com.limbing.limbing.rank.internal.gymvisit.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 지도(암장별 방문 빈도) 조회 요청 (RANK-007). */
@Schema(description = "지도(암장별 방문 빈도) 조회 요청")
public record GymVisitRequest(

        @Schema(description = "기간. 생략하면 MONTH", example = "MONTH", allowableValues = {"YEAR", "MONTH"})
        String period,

        @Schema(description = "연도. 생략하면 내 timezone 의 올해. 올해 이후는 400 RANK_FUTURE_PERIOD", example = "2026")
        Integer year,

        @Schema(description = "period=MONTH 일 때 월 1~12. year·month 를 모두 생략하면 이번 달이고 하나만 주면 400. "
                + "이번 달 이후는 400 RANK_FUTURE_PERIOD", example = "9")
        Integer month
) {
}
