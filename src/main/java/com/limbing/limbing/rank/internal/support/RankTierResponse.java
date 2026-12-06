package com.limbing.limbing.rank.internal.support;

import java.math.BigDecimal;

import com.limbing.limbing.rank.internal.tier.TierRank;
import com.limbing.limbing.user.UserTierInfo;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 랭킹 행의 티어 배지 (RANK-001 ⑥⑪). 프로필 저장 레이팅에서 파생한 값이며 보드 기간과 무관하다. */
@Schema(description = "티어 배지. 언랭크이거나 차단 관계인 행은 이 객체가 null 이다")
public record RankTierResponse(
        @Schema(description = "티어", example = "GOLD")
        String tier,
        @Schema(description = "디비전. 3=III, 2=II, 1=I. 단일 디비전 티어(MASTER)면 null", example = "3")
        Integer division,
        @Schema(description = "현재 디비전의 하한(포함)", example = "600")
        BigDecimal floor,
        @Schema(description = "다음 디비전의 하한. 최상위 티어면 null", example = "900", nullable = true)
        BigDecimal nextFloor,
        @Schema(description = "다음 디비전까지 남은 레이팅. 최상위 티어면 null", example = "120.4", nullable = true)
        BigDecimal pointsToNext
) {

    public static RankTierResponse from(UserTierInfo info) {
        return info == null ? null
                : new RankTierResponse(info.tier(), info.division(), info.floor(), info.nextFloor(),
                        info.pointsToNext());
    }

    public static RankTierResponse from(TierRank rank) {
        return rank == null ? null
                : new RankTierResponse(rank.tier().name(), rank.division(), rank.floor(), rank.nextFloor(),
                        rank.pointsToNext());
    }
}
