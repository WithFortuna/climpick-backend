package com.limbing.limbing.rank.internal.celebration.dto;

import com.limbing.limbing.user.Tier;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** 승급 연출을 본 뒤 보내는 확인 (RANK-009). 조회 응답의 {@code tier} 를 그대로 담는다. */
public record TierCelebrationSeenRequest(
        @Schema(description = "연출을 본 티어. 조회 응답의 tier 값", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Tier tier
) {
}
