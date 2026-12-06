package com.limbing.limbing.rank.internal.support;

import com.limbing.limbing.rank.internal.util.PersonalPeriod;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "조회한 기간. 요청에서 연·월을 생략했으면 서버가 정한 기본값(주인 timezone 의 이번 해·달)이 담긴다")
public record PersonalPeriodResponse(

        @Schema(description = "기간 종류", example = "MONTH", allowableValues = {"YEAR", "MONTH"})
        String type,

        @Schema(description = "연도", example = "2026")
        int year,

        @Schema(description = "월 1~12. type 이 YEAR 면 null", example = "9", nullable = true)
        Integer month
) {

    public static PersonalPeriodResponse from(PersonalPeriod period) {
        return new PersonalPeriodResponse(period.type().name(), period.year(), period.month());
    }
}
