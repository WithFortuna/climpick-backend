package com.limbing.limbing.common.security.internal.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "auth.jwt")
public record JwtProperties(
        String issuer,
        String accessSecret,
        Duration accessTokenTtl
) {
    private static final String ACCESS_BLACKLIST_PREFIX = "auth:access-token-blacklist:";
    private static final String USER_INVALIDATION_PREFIX = "auth:access-token-invalidation:user:";

    public byte[] secretBytes() {
        return accessSecret.getBytes(StandardCharsets.UTF_8);
    }

    public String blacklistKey(String jti) {
        return ACCESS_BLACKLIST_PREFIX + jti;
    }

    public String userInvalidationKey(Long userId) {
        return USER_INVALIDATION_PREFIX + userId;
    }
}
