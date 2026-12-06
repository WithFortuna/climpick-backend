package com.limbing.limbing.rank.internal.personalbest.dto;

import java.util.List;

import com.limbing.limbing.rank.internal.support.PersonalPeriodResponse;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Personal Best (암장별 내 최고 기록). 암장을 고르지 않으면 전체 암장")
public record PersonalBestResponse(

        @Schema(description = "고른 암장. 전체 암장이면 null", nullable = true)
        PersonalBestGymResponse gym,

        @Schema(description = "조회한 기간")
        PersonalPeriodResponse period,

        @Schema(description = "난이도 칩(전체 칩은 클라이언트가 붙인다). 암장을 고르면 암장 자체 난이도, 전체 암장이면 통합 "
                + "난이도다. sortOrder 오름차순. 선택한 칩과 무관하게 기간 내 전부")
        List<PersonalBestChipResponse> difficulties,

        @Schema(description = "선택한 난이도 최고 기록. 기간 내 해당 기록이 없으면 null", nullable = true)
        PersonalBestSummaryResponse best,

        @Schema(description = "선택한 칩·기간의 영상 수(그리드 전체 건수)", example = "12")
        long videoCount,

        @Schema(description = "그리드. 등반일 내림차순 → 기록 ID 내림차순, 한 페이지 최대 30건")
        List<PersonalBestRecordResponse> rows,

        @Schema(description = "다음 페이지 커서. 다음 페이지가 없으면 null", nullable = true)
        String nextCursor,

        @Schema(description = "다음 페이지 존재 여부", example = "false")
        boolean hasNext
) {
}
