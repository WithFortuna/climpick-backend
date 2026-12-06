package com.limbing.limbing.user;

import io.swagger.v3.oas.annotations.media.Schema;

public record UserResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "용감한 판다") String nickname,
        @Schema(example = "https://example.com/profile.jpg") String profileUrl,
        @Schema(example = "볼더링을 좋아합니다") String bio,
        @Schema(example = "USER") String role
) {
}
