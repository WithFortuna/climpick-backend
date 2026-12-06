package com.limbing.limbing.rank.internal.personalbest.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "그리드 한 칸. 누르면 영상 상세(FEED-002)로 간다")
public record PersonalBestRecordResponse(

        @Schema(description = "기록 ID", example = "1024")
        Long recordId,

        @Schema(description = "기록한 암장")
        PersonalBestGymResponse gym,

        @Schema(description = "재생용 영상 URL",
                example = "https://example-bucket.s3.ap-northeast-2.amazonaws.com/records/abc123_1720000000000.mp4")
        String videoUrl,

        @Schema(description = "썸네일 URL. 아직 만들어지지 않았으면 null", nullable = true)
        String thumbnailUrl,

        @Schema(description = "통합 난이도. 암장 난이도가 없거나 통합 난이도에 매핑되지 않았으면 null", nullable = true)
        StandardDifficulty standardDifficulty,

        @Schema(description = "홀드 색. 기록에 홀드 색이 없으면 null", nullable = true)
        HoldColor holdColor,

        @Schema(description = "암장 난이도(COLOR·LABEL). 난이도를 입력하지 않은 기록이면 null", nullable = true)
        PersonalBestDifficultyResponse gymDifficulty,

        @Schema(description = "등반일", example = "2026-09-14")
        LocalDate climbDate,

        @Schema(description = "기록 본문. 없으면 null", nullable = true, example = "드디어 완등!")
        String content
) {

    @Schema(description = "통합 난이도")
    public record StandardDifficulty(

            @Schema(description = "통합 난이도 ID", example = "6")
            Long standardDifficultyId,

            @Schema(description = "통합 난이도 이름", example = "V5")
            String name
    ) {
    }

    @Schema(description = "홀드 색")
    public record HoldColor(

            @Schema(description = "색 코드. 아직 검수되지 않은 색이면 null", nullable = true, example = "RED")
            String name,

            @Schema(description = "그 암장이 실제로 쓰는 색", example = "#FF0000")
            String hexCode
    ) {
    }
}
