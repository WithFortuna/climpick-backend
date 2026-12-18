package com.limbing.limbing.rank.internal.segment.dto;

import java.math.BigDecimal;

import com.limbing.limbing.rank.internal.segment.service.pacepusher.PacePusherStandings.PacePusherStanding;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Pace Pusher 행")
public record PacePusherRowResponse(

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

        @Schema(description = "합산 점수 = 방문 항 f(visitDays) + 10 × completedCount (소수 첫째 자리)",
                example = "240.0")
        BigDecimal score,

        @Schema(description = "방문 일수(영상 있는 기록의 고유 등반일 수, 완등 여부 무관)", example = "12")
        int visitDays,

        @Schema(description = "영상 있는 완등 기록 수(재완등 각각 집계)", example = "12")
        long completedCount
) {

    public static PacePusherRowResponse of(PacePusherStanding standing, SegmentIdentity identity) {
        return new PacePusherRowResponse(
                standing.rank(),
                standing.userId(),
                identity.nickname(),
                identity.profileUrl(),
                identity.blocked(),
                standing.score(),
                standing.visitDays(),
                standing.completedCount());
    }
}
