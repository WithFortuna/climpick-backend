package com.limbing.limbing.notification.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** [INTERNAL] 성취 푸시 상한 설정 바인딩. */
@Configuration
@EnableConfigurationProperties(AchievementPushThrottleProperties.class)
class AchievementPushThrottleConfig {
}
