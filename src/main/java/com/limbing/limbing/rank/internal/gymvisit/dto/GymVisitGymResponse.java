package com.limbing.limbing.rank.internal.gymvisit.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "방문한 암장 하나")
public record GymVisitGymResponse(

        @Schema(description = "암장 ID", example = "3")
        Long gymId,

        @Schema(description = "암장 이름", example = "더클라임 강남")
        String name,

        @Schema(description = "지역", nullable = true, example = "서울 강남구")
        String region,

        @Schema(description = "위도. 좌표가 없는 암장이면 null — 리스트에만 나온다", nullable = true, example = "37.4979")
        BigDecimal latitude,

        @Schema(description = "경도. 좌표가 없는 암장이면 null — 리스트에만 나온다", nullable = true, example = "127.0276")
        BigDecimal longitude,

        @Schema(description = "방문 횟수 — 이 암장에 기록을 남긴 고유 날짜 수", example = "8")
        long visitCount,

        @Schema(description = "완등 기록 수(영상 무관)", example = "22")
        long completedCount
) {
}
