package com.limbing.limbing.rank.internal.leaderboard.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "월별 레이팅 추이 한 칸. 그 달 말일(이번 달은 오늘)로 끝나는 6개월 창으로 다시 계산한 레이팅이다")
public record MonthlyRatingResponse(

        @Schema(description = "연월(사용자 타임존 기준)", example = "2026-04")
        String yearMonth,

        @Schema(description = "그 달 말 시점의 레이팅. 헤더 레이팅과 같은 공식·스케일이며 지금의 기록·난이도 매핑으로 계산한다. "
                + "그 시점 창에 표본이 없었으면 null", example = "412.3", nullable = true)
        BigDecimal rating
) {
}
