package com.limbing.limbing.rank.internal.leaderboard.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리더보드 내 점수 상세")
public record LeaderboardDetailResponse(

        @Schema(description = "레이팅")
        LeaderboardRatingResponse rating,

        @Schema(description = "전체 순위. 언랭크면 null", example = "128")
        Long rank,

        @Schema(description = "같은 랭크대(같은 티어) 순위. 언랭크면 null", example = "17")
        Long sameTierRank,

        @Schema(description = "전체 랭킹 인원. 언랭크면 null", example = "1532")
        Long total,

        @Schema(description = "같은 랭크대 인원. 언랭크면 null", example = "210")
        Long sameTierTotal,

        @Schema(description = "반영된 기록 중 최고 통합 난이도. 반영 기록이 없으면 null")
        HighestDifficultyResponse highestDifficulty,

        @Schema(description = "6개월 창 안 표본(영상 있는 완등 · 통합 난이도 매핑)의 고유 암장 수. 상위 200 절단 전 전체 기준",
                example = "4")
        long visitedGymCount,

        @Schema(description = "월별 레이팅 추이. 지금 6개월 창이 걸친 달력의 달 전부(보통 7칸), 오래된 달부터. 칸마다 그 달 말 시점의 레이팅이며 "
                + "마지막 칸은 오늘 기준이다. 언랭크면 빈 배열")
        List<MonthlyRatingResponse> monthlyTrend,

        @Schema(description = "반영된 기록(score_value 내림차순 → 등반일 내림차순 → 기록 ID 내림차순)")
        List<LeaderboardRecordResponse> records,

        @Schema(description = "records 다음 페이지 커서. 다음 페이지가 없으면 null")
        String nextCursor,

        @Schema(description = "records 다음 페이지 존재 여부", example = "true")
        boolean hasNext
) {
}
