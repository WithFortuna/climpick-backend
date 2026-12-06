package com.limbing.limbing.rank.internal.segment.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "암장 × 기간 창의 레이팅. 산식은 프로필 레이팅과 같고 상위 200 절단이 없다")
public record KogRatingResponse(

        @Schema(description = "레이팅(소수 첫째 자리)", example = "412.3")
        BigDecimal value,

        @Schema(description = "레이팅 표본 수 n(통합 난이도에 매핑된 영상 있는 완등)", example = "37")
        int sampleCount
) {
}
