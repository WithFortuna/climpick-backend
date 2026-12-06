package com.limbing.limbing.common.security.internal.auth;

import java.time.Instant;

public record AuthenticatedUser(
        Long userId,
        Role role,
        boolean onboarded,
        String accessTokenJti,
        Instant accessTokenExpiresAt
) {
}
