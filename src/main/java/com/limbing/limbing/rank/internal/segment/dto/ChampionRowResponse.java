package com.limbing.limbing.rank.internal.segment.dto;

import java.time.LocalDate;

import com.limbing.limbing.rank.internal.segment.service.champion.ChampionStandings.ChampionStanding;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Champion 행")
public record ChampionRowResponse(

        @Schema(description = "순위. 동점은 동순위", example = "1")
        long rank,

        @Schema(description = "사용자 ID", example = "42")
        Long userId,

        @Schema(description = "닉네임. 차단 관계면 null", nullable = true)
        String nickname,

        @Schema(description = "프로필 이미지. 차단 관계면 null", nullable = true)
        String profileUrl,

        @Schema(description = "어느 방향이든 차단 관계인지", example = "false")
        boolean blocked,

        @Schema(description = "선택 난이도의 영상 있는 완등 기록 수(재완등 각각 집계)", example = "8")
        long completedCount,

        @Schema(description = "선택 난이도의 최근 완등일", example = "2026-09-20")
        LocalDate lastClimbDate
) {

    public static ChampionRowResponse of(ChampionStanding standing, SegmentIdentity identity) {
        return new ChampionRowResponse(
                standing.rank(),
                standing.userId(),
                identity.nickname(),
                identity.profileUrl(),
                identity.blocked(),
                standing.score().longValueExact(),
                standing.lastClimbDate());
    }
}
