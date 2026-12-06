package com.limbing.limbing.rank.internal.segment.dto;

import java.util.List;

import com.limbing.limbing.rank.internal.util.SegmentPeriod;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "세그먼트 보드 메인. 보드마다 1·2·3위와 내 행")
public record SegmentSummaryResponse(

        SegmentGymResponse gym,

        @Schema(description = "기간", example = "MONTH")
        SegmentPeriod period,

        KogPreview kog,

        PacePusherPreview pacePusher,

        ChampionPreview champion
) {

    @Schema(description = "KOG 미리보기")
    public record KogPreview(

            @Schema(description = "통합 난이도 미매핑 암장이면 false. 이때 top 은 비고 me 는 null", example = "true")
            boolean available,

            List<KogRowResponse> top,

            @Schema(nullable = true)
            KogRowResponse me
    ) {
    }

    @Schema(description = "Pace Pusher 미리보기")
    public record PacePusherPreview(

            List<PacePusherRowResponse> top,

            @Schema(nullable = true)
            PacePusherRowResponse me
    ) {
    }

    @Schema(description = "Champion 미리보기. 난이도는 상세 목록의 기본 난이도 규칙으로 고른다")
    public record ChampionPreview(

            @Schema(nullable = true)
            ChampionDifficultyResponse gymDifficulty,

            List<ChampionRowResponse> top,

            @Schema(nullable = true)
            ChampionRowResponse me
    ) {
    }
}
