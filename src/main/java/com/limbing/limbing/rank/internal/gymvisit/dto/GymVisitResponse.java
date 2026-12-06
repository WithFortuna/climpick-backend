package com.limbing.limbing.rank.internal.gymvisit.dto;

import java.util.List;

import com.limbing.limbing.rank.internal.support.PersonalPeriodResponse;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "지도(암장별 방문 빈도)")
public record GymVisitResponse(

        @Schema(description = "조회한 기간")
        PersonalPeriodResponse period,

        @Schema(description = "방문한 암장 수(gyms 길이)", example = "4")
        int totalGyms,

        @Schema(description = "방문한 암장. 방문 횟수 내림차순 → 완등 수 내림차순 → 암장 이름 오름차순. 페이지네이션 없이 전부")
        List<GymVisitGymResponse> gyms
) {
}
