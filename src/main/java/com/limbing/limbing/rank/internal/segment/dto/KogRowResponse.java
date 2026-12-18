package com.limbing.limbing.rank.internal.segment.dto;

import com.limbing.limbing.rank.internal.segment.service.kog.KogStandings.KogStanding;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "KOG 행. 티어는 싣지 않는다(10.1 ⑩)")
public record KogRowResponse(

        @Schema(description = "순위. 동점은 동순위이고 다음 순위는 건너뛴다(1·2·2·4)", example = "1")
        long rank,

        @Schema(description = "사용자 ID", example = "42")
        Long userId,

        @Schema(description = "닉네임. 차단 관계면 null", nullable = true, example = "볼더러")
        String nickname,

        @Schema(description = "프로필 이미지. 차단 관계면 null", nullable = true)
        String profileUrl,

        @Schema(description = "어느 방향이든 차단 관계인지. true 면 신원을 가린다", example = "false")
        boolean blocked,

        KogRatingResponse rating,

        @Schema(description = "이 암장·기간의 영상 있는 완등 수. 통합 난이도 미매핑·난이도 미입력 완등도 센다(레이팅 표본 수 이상)", example = "41")
        long completedCount,

        @Schema(nullable = true)
        KogHighestDifficultyResponse highestDifficulty
) {

    public static KogRowResponse of(KogStanding standing, SegmentIdentity identity) {
        return new KogRowResponse(
                standing.rank(),
                standing.userId(),
                identity.nickname(),
                identity.profileUrl(),
                identity.blocked(),
                new KogRatingResponse(standing.score(), standing.sampleCount()),
                standing.completedCount(),
                standing.highestStandardDifficultyId() == null
                        ? null
                        : new KogHighestDifficultyResponse(standing.highestStandardDifficultyId(),
                                standing.highestStandardDifficultyName()));
    }
}
