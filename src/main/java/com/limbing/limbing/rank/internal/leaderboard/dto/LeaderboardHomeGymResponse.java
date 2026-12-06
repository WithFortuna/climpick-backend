package com.limbing.limbing.rank.internal.leaderboard.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "내 카드의 홈짐. 지정 홈짐이 활성이면 그것, 아니면 완등 기록이 가장 많은 활성 암장(USER-008 ②, 프로필 홈짐과 같은 규칙)")
public record LeaderboardHomeGymResponse(

        @Schema(description = "암장 ID", example = "12")
        Long gymId,

        @Schema(description = "암장 이름", example = "더클라임 강남")
        String name
) {
}
