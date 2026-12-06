package com.limbing.limbing.rank.internal.support;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 랭킹 행의 레이팅. 톺아보기는 선택한 기간 창의 레이팅이며 상위 200 절단이 없다. */
@Schema(description = "레이팅. available=false 면 value 는 null")
public record RankRatingResponse(
        @Schema(description = "산출 여부. 창 안 표본이 1건 이상이면 true", example = "true")
        boolean available,
        @Schema(description = "레이팅(소수 첫째 자리)", example = "412.3", nullable = true)
        BigDecimal value,
        @Schema(description = "합산에 들어간 표본(영상 있는 완등) 수", example = "57")
        int sampleCount,
        @Schema(description = "합산 상한. 상한이 없는 보드(톺아보기)는 null", example = "null", nullable = true)
        Integer maxSampleSize
) {

    /** 기간 창의 모든 표본을 합산하는 보드의 레이팅. 상한이 없어 {@code maxSampleSize} 는 null 이다. */
    public static RankRatingResponse uncapped(BigDecimal value, int sampleCount) {
        if (sampleCount < 1 || value == null) {
            return new RankRatingResponse(false, null, 0, null);
        }
        return new RankRatingResponse(true, value, sampleCount, null);
    }
}
