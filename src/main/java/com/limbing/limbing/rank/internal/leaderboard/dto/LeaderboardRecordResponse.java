package com.limbing.limbing.rank.internal.leaderboard.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "레이팅에 반영된 기록")
public record LeaderboardRecordResponse(

        @Schema(description = "기록 ID", example = "1024")
        Long recordId,

        @Schema(description = "썸네일 URL. 아직 생성되지 않았으면 null")
        String thumbnailUrl,

        @Schema(description = "암장 ID", example = "12")
        Long gymId,

        @Schema(description = "암장 이름. 삭제된 암장이면 null", example = "더클라임 강남")
        String gymName,

        @Schema(description = "통합 난이도 이름(점수의 근거)", example = "V5")
        String difficultyName,

        @Schema(description = "등반일", example = "2026-09-20")
        LocalDate climbDate,

        @Schema(description = "이 기록이 레이팅 1항에 더한 점수(score_value)", example = "450")
        int score
) {
}
