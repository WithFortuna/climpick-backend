package com.limbing.limbing.notification.internal.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * [INTERNAL] 사용자별 성취 푸시 상한.
 *
 * @param window   상한을 세는 고정 창. 창 안 첫 푸시에서 열린다.
 * @param maxCount 창 안에서 보내는 성취 푸시 최대 건수. 넘으면 인앱 알림만 남기고 푸시는 보내지 않는다.
 */
@Validated
@ConfigurationProperties(prefix = "notification.achievement-push-throttle")
public record AchievementPushThrottleProperties(
        @NotNull Duration window,
        @Positive int maxCount
) {

    public AchievementPushThrottleProperties {
        // 1ms 미만이면 PEXPIRE 가 0 이하가 되어 키가 바로 지워지고, 상한이 오류 없이 꺼진 채로 돈다.
        if (window == null || window.toMillis() <= 0) {
            throw new IllegalArgumentException("notification.achievement-push-throttle.window must be at least 1ms: "
                    + window);
        }
    }
}
