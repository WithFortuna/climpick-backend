package com.limbing.limbing.rank.internal.lookback.dto;

import java.util.List;

import com.limbing.limbing.rank.internal.support.RankRatingResponse;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 톺아보기 내 점수 상세 (RANK-004 ⑦). */
@Schema(description = "톺아보기 내 점수 상세")
public record LookbackDetailResponse(
        @Schema(description = "선택한 기간의 내 레이팅")
        RankRatingResponse rating,
        @Schema(description = "이 필터 모집단에서의 내 순위. 순위에 없으면 null", example = "12", nullable = true)
        Long rank,
        @Schema(description = "rank 가 null 인 이유. 목록 응답의 me.excludedReason 과 같다",
                example = "UNRANKED", nullable = true)
        LookbackExcludedReason excludedReason,
        @Schema(description = "기간 안 표본(영상 있는 완등) 수 = 레이팅의 n", example = "57")
        int completedCount,
        @Schema(description = "기간 안 가장 높은 통합 난이도. 표본이 없으면 null", nullable = true)
        LookbackHighestDifficultyResponse highestDifficulty,
        @Schema(description = "기간 안 표본의 고유 암장 수", example = "4")
        int visitedGymCount,
        @Schema(description = "점수 추이")
        LookbackTrendResponse trend,
        @Schema(description = "기간 안 표본 기록. climbDate DESC, recordId DESC")
        List<LookbackRecordResponse> records,
        @Schema(description = "기록 목록 다음 페이지 커서. 마지막 페이지면 null", nullable = true)
        String nextCursor,
        @Schema(description = "기록 목록 다음 페이지 존재 여부", example = "true")
        boolean hasNext
) {
}
