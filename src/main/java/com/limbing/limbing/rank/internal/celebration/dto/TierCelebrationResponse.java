package com.limbing.limbing.rank.internal.celebration.dto;

import com.limbing.limbing.rank.internal.celebration.domain.TierCelebration;
import com.limbing.limbing.rank.internal.tier.TierRank;
import com.limbing.limbing.user.Tier;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 승급 연출 조회 응답 (RANK-009).
 *
 * @param pending        연출을 아직 보지 않은 승급이 남아 있는지. 서버가 판단한다
 * @param tier           현재 티어. 언랭크면 null
 * @param division       현재 디비전(3=III, 2=II, 1=I). 언랭크·마스터면 null
 * @param celebratedTier 마지막으로 연출을 본 티어. 없으면 null
 */
public record TierCelebrationResponse(
        @Schema(description = "연출을 아직 보지 않은 승급이 남아 있으면 true") boolean pending,
        @Schema(description = "현재 티어. 언랭크면 null", nullable = true) Tier tier,
        @Schema(description = "현재 디비전(3=III, 2=II, 1=I). 언랭크·MASTER 면 null", nullable = true) Integer division,
        @Schema(description = "마지막으로 연출을 본 티어. 없으면 null", nullable = true) Tier celebratedTier
) {

    public static TierCelebrationResponse of(TierRank current, Tier celebratedTier) {
        Tier currentTier = current == null ? null : current.tier();
        Integer division = current == null ? null : current.division();
        return new TierCelebrationResponse(TierCelebration.isPending(currentTier, celebratedTier), currentTier,
                division, celebratedTier);
    }
}
