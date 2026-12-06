package com.limbing.limbing.rank.internal.lookback.dto;

import com.limbing.limbing.rank.internal.config.LookbackBandProperties;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 성별 조건 선택지. */
@Schema(description = "성별 조건 선택지")
public record LookbackGenderOptionResponse(
        @Schema(description = "요청 파라미터에 넣는 코드", example = "MALE")
        String code,
        @Schema(description = "표시 라벨", example = "남자")
        String label
) {

    public static LookbackGenderOptionResponse from(LookbackBandProperties.GenderOption option) {
        return new LookbackGenderOptionResponse(option.code(), option.label());
    }
}
