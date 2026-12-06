package com.limbing.limbing.crew;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Crew 모듈이 외부에 노출하는 크루 멤버 요약 DTO.
 */
@Schema(description = "크루 멤버 요약 정보")
public record CrewMemberInfo(
        @Schema(description = "멤버 사용자 ID", example = "42")
        Long userId,

        @Schema(description = "크루 내 역할", example = "LEADER", allowableValues = {"LEADER", "MEMBER"})
        String role,

        @Schema(description = "가입 시각", example = "2026-07-02T10:15:30Z")
        Instant joinedAt
) {
}
