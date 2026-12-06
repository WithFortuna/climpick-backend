package com.limbing.limbing.rank.internal.leaderboard.dto;

import com.limbing.limbing.rank.internal.support.RankTierResponse;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리더보드 행")
public record LeaderboardRowResponse(

        @Schema(description = "순위. 동점은 같은 순위이고 다음 순위는 인원만큼 건너뛴다(1, 2, 2, 4)", example = "2")
        long rank,

        @Schema(description = "사용자 ID. 차단된 행에도 있다", example = "42")
        Long userId,

        @Schema(description = "닉네임. blocked 면 null", example = "클라이머")
        String nickname,

        @Schema(description = "프로필 이미지 URL. blocked 면 null")
        String profileUrl,

        @Schema(description = "홈짐 이름. 지정 홈짐이 활성이면 그것, 아니면 완등 기록이 가장 많은 활성 암장(USER-008 ②, 프로필 홈짐과 같은 규칙). 둘 다 없거나 blocked 면 null", example = "더클라임 강남")
        String homeGymName,

        @Schema(description = "티어. blocked 면 null")
        RankTierResponse tier,

        @Schema(description = "레이팅")
        LeaderboardRatingResponse rating,

        @Schema(description = "내가 차단했거나 나를 차단한 사용자. true 면 신원(닉네임·이미지·홈짐)과 티어를 가린다. 순위·레이팅은 그대로다",
                example = "false")
        boolean blocked
) {

    /**
     * 차단 관계는 보는 사람마다 다르므로 캐시한 행 위에 입힌다(10.1 ⑦). 티어도 가린다 — 차단한 상대의 티어는
     * null 이다(RANK-001 ⑦). 톺아보기 행과 같은 규칙이다.
     */
    public LeaderboardRowResponse masked() {
        return new LeaderboardRowResponse(rank, userId, null, null, null, null, rating, true);
    }
}
