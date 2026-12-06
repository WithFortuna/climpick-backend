package com.limbing.limbing.crew;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 크루 프로필의 "이번 주 활동" 요약 — 크루원들이 올린 등반 인증(ACTIVE) 기준.
 *
 * <p>완등 기록 기준 상세 통계·개인 순위는 크루원 전용 주간 리포트에만 있다.
 */
@Schema(description = "이번 주 활동 요약 (등반 인증 기준, 조회자 타임존 기준 월~일)")
public record CrewWeeklyActivityResponse(
        @Schema(description = "주 시작일 (월요일)", example = "2026-07-13")
        LocalDate weekStartDate,

        @Schema(description = "주 종료일 (일요일)", example = "2026-07-19")
        LocalDate weekEndDate,

        @Schema(description = "이번 주 등반 인증 수", example = "12")
        long checkinCount,

        @Schema(description = "이번 주 인증을 남긴 크루원 수", example = "7")
        long activeMemberCount,

        @Schema(description = "이번 주 인증에 기록된 서로 다른 암장 수", example = "2")
        long visitedGymCount,

        @Schema(description = "가장 많이 인증된 암장. 암장이 기록된 인증이 없으면 null", nullable = true)
        MostVisitedGym mostVisitedGym
) {

    @Schema(description = "최다 인증 암장")
    public record MostVisitedGym(
            @Schema(description = "암장 ID", example = "3")
            Long gymId,

            @Schema(description = "암장 이름 (조회 불가면 null)", example = "더클라임 강남점", nullable = true)
            String gymName,

            @Schema(description = "이번 주 해당 암장 인증 수", example = "8")
            long visitCount
    ) {
    }
}
