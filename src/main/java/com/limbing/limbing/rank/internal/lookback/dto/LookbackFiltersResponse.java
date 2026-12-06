package com.limbing.limbing.rank.internal.lookback.dto;

import java.util.List;

import com.limbing.limbing.rank.internal.config.LookbackBandProperties;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 톺아보기 조건 구간 목록 (RANK-004 ④). */
@Schema(description = "톺아보기 조건 구간 목록. 클라이언트는 경계를 하드코딩하지 않고 이 목록을 그린다")
public record LookbackFiltersResponse(
        @Schema(description = "성별")
        List<LookbackGenderOptionResponse> gender,
        @Schema(description = "나이대. 나이 = 올해(UTC) − 출생 연도")
        List<LookbackBandResponse> ageBand,
        @Schema(description = "체중(kg)")
        List<LookbackBandResponse> weightBand,
        @Schema(description = "키(cm)")
        List<LookbackBandResponse> heightBand,
        @Schema(description = "리치. 에이프 인덱스(팔 길이 − 키, cm)로 나눈다")
        List<LookbackBandResponse> reachBand
) {

    public static LookbackFiltersResponse from(LookbackBandProperties properties) {
        return new LookbackFiltersResponse(
                properties.gender().stream().map(LookbackGenderOptionResponse::from).toList(),
                bands(properties, LookbackBandProperties.Axis.AGE),
                bands(properties, LookbackBandProperties.Axis.WEIGHT),
                bands(properties, LookbackBandProperties.Axis.HEIGHT),
                bands(properties, LookbackBandProperties.Axis.REACH));
    }

    private static List<LookbackBandResponse> bands(LookbackBandProperties properties,
            LookbackBandProperties.Axis axis) {
        return properties.bandsOf(axis).stream().map(LookbackBandResponse::from).toList();
    }
}
