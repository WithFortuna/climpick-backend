package com.limbing.limbing.rank.internal.support;

/**
 * [INTERNAL] 보는 사람 기준으로 가린 행 신원. {@code blocked} 면 닉네임·프로필·홈짐·티어가 null 이다(10.1 ⑦,
 * RANK-001 ⑦).
 */
public record RankIdentity(
        Long userId,
        String nickname,
        String profileUrl,
        String homeGymName,
        RankTierResponse tier,
        boolean blocked
) {
}
