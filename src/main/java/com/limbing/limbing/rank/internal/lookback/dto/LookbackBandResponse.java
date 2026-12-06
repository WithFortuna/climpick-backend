package com.limbing.limbing.rank.internal.lookback.dto;

import com.limbing.limbing.rank.internal.config.LookbackBandProperties;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 구간 조건 선택지. 양 끝 포함이며 null 이면 그쪽이 열려 있다. */
@Schema(description = "구간 조건 선택지. min·max 는 양 끝 포함이며 null 이면 그쪽이 열려 있다")
public record LookbackBandResponse(
        @Schema(description = "요청 파라미터에 넣는 코드", example = "AGE_20S")
        String code,
        @Schema(description = "표시 라벨", example = "20대")
        String label,
        @Schema(description = "하한(포함). 첫 구간은 null", example = "20", nullable = true)
        Integer min,
        @Schema(description = "상한(포함). 끝 구간은 null", example = "29", nullable = true)
        Integer max
) {

    public static LookbackBandResponse from(LookbackBandProperties.Band band) {
        return new LookbackBandResponse(band.code(), band.label(), band.min(), band.max());
    }
}
