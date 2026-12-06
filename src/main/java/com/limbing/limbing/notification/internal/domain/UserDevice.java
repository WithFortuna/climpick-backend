package com.limbing.limbing.notification.internal.domain;

import java.time.Instant;

import com.limbing.limbing.notification.internal.domain.vo.DevicePlatform;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/** 푸시 토큰은 기기 단위다. 다른 사용자가 같은 기기에 로그인하면 소유자를 이전한다. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class UserDevice {

    private Long id;

    private Long userId;

    private String pushToken;

    private DevicePlatform platform;

    private boolean active;

    private Instant lastSeenAt;

    public static UserDevice register(Long userId, String pushToken, DevicePlatform platform, Instant lastSeenAt) {
        return UserDevice.builder()
            .userId(userId)
            .pushToken(pushToken)
            .platform(platform)
            .active(true)
            .lastSeenAt(lastSeenAt)
            .build();
    }

    public static UserDevice of(Long id, Long userId, String pushToken, DevicePlatform platform,
                                boolean active, Instant lastSeenAt) {
        return UserDevice.builder()
            .id(id)
            .userId(userId)
            .pushToken(pushToken)
            .platform(platform)
            .active(active)
            .lastSeenAt(lastSeenAt)
            .build();
    }

    public void transferTo(Long newUserId, DevicePlatform newPlatform, Instant seenAt) {
        this.userId = newUserId;
        this.platform = newPlatform;
        this.active = true;
        this.lastSeenAt = seenAt;
    }

    public void deactivate() {
        this.active = false;
    }
}
