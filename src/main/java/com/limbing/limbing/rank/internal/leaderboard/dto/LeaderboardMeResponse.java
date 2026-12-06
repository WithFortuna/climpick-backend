package com.limbing.limbing.rank.internal.leaderboard.dto;

import com.limbing.limbing.rank.internal.support.RankTierResponse;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "내 카드. 탭·페이지와 무관하게 항상 같은 값이다")
public record LeaderboardMeResponse(

        @Schema(description = "내 사용자 ID", example = "7")
        Long userId,

        @Schema(description = "닉네임", example = "클라이머")
        String nickname,

        @Schema(description = "프로필 이미지 URL")
        String profileUrl,

        @Schema(description = "홈짐. 지정 홈짐이 활성이면 그것, 아니면 완등 기록이 가장 많은 활성 암장(USER-008 ②, 프로필 홈짐과 같은 규칙). 둘 다 없으면 null")
        LeaderboardHomeGymResponse homeGym,

        @Schema(description = "티어. 언랭크면 null")
        RankTierResponse tier,

        @Schema(description = "레이팅")
        LeaderboardRatingResponse rating,

        @Schema(description = "전체 순위. 언랭크면 null", example = "128")
        Long rank,

        @Schema(description = "같은 랭크대(같은 티어) 순위. 언랭크면 null", example = "17")
        Long sameTierRank
) {
}
