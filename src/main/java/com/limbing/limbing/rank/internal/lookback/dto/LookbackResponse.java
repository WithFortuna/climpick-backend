package com.limbing.limbing.rank.internal.lookback.dto;

import java.util.List;

import com.limbing.limbing.rank.internal.support.RankRowResponse;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 톺아보기 목록 응답 (RANK-004 ⑥). */
@Schema(description = "톺아보기 목록")
public record LookbackResponse(
        @Schema(description = "내 점수 카드")
        LookbackMeResponse me,
        @Schema(description = "순위 행. rating DESC, userId ASC")
        List<RankRowResponse> rows,
        @Schema(description = "다음 페이지 커서. 마지막 페이지면 null", nullable = true)
        String nextCursor,
        @Schema(description = "다음 페이지 존재 여부", example = "true")
        boolean hasNext,
        @Schema(description = "이 필터 모집단의 인원", example = "1234")
        long total,
        @Schema(description = "적용된 필터의 표시 문자열. 기간 → 범위 → 나이 → 성별 → 체중 → 키 → 리치 순",
                example = "[\"2026년 8월\", \"크루 주말볼더\", \"20대\", \"남자\"]")
        List<String> filterSummary
) {
}
