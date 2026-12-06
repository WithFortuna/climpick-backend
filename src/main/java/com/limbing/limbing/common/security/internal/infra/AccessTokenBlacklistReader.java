package com.limbing.limbing.common.security.internal.infra;

import java.time.Instant;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.limbing.limbing.common.security.internal.auth.JwtProperties;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class AccessTokenBlacklistReader {
    private final StringRedisTemplate redisTemplate;
    private final JwtProperties jwtProperties;

    public boolean isBlacklisted(String accessTokenJti) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(jwtProperties.blacklistKey(accessTokenJti)));
    }

    public boolean isIssuedBeforeUserInvalidation(Long userId, Instant issuedAt) {
        String cutoffMillis = redisTemplate.opsForValue().get(jwtProperties.userInvalidationKey(userId));
        if (cutoffMillis == null) {
            return false;
        }
        Instant cutOff = Instant.ofEpochMilli(Long.valueOf(cutoffMillis));

        return issuedAt.isBefore(cutOff);
    }
}
