package com.limbing.limbing.rank.internal.support;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 랭킹 목록 행 (RANK-003 ③ 과 같은 형태). */
@Schema(description = "랭킹 목록 행. blocked=true 면 nickname·profileUrl·homeGymName·tier 가 null 이다")
public record RankRowResponse(
        @Schema(description = "순위. 동점은 같은 순위이고 다음 순위는 인원만큼 건너뛴다(1·2·2·4)", example = "2")
        long rank,
        @Schema(description = "사용자 ID", example = "42")
        Long userId,
        @Schema(description = "닉네임. 차단 관계면 null", example = "볼더러", nullable = true)
        String nickname,
        @Schema(description = "프로필 이미지 URL. 차단 관계면 null", nullable = true)
        String profileUrl,
        @Schema(description = "홈짐 이름. 지정 홈짐이 활성이면 그것, 아니면 완등 기록이 가장 많은 활성 암장(USER-008 ②, 프로필 홈짐과 같은 규칙). 둘 다 없거나 차단 관계면 null", example = "더클라임 강남", nullable = true)
        String homeGymName,
        @Schema(description = "티어 배지. 언랭크·차단 관계면 null", nullable = true)
        RankTierResponse tier,
        @Schema(description = "이 보드의 레이팅")
        RankRatingResponse rating,
        @Schema(description = "나와 어느 방향이든 차단 관계인지. true 면 클라이언트가 신원을 가린다", example = "false")
        boolean blocked
) {

    public static RankRowResponse of(RankedUser rankedUser, RankIdentity identity, RankRatingResponse rating) {
        return new RankRowResponse(rankedUser.rank(), rankedUser.userId(), identity.nickname(),
                identity.profileUrl(), identity.homeGymName(), identity.tier(), rating, identity.blocked());
    }
}
