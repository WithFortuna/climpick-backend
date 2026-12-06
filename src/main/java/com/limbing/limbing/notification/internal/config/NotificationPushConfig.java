package com.limbing.limbing.notification.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * [INTERNAL] 푸시 설정 바인딩. FCM 을 끈 환경에서도 설정 빈은 있어야 한다 — 데이터 전용 메시지 서비스가 스위치를 읽는다.
 */
@Configuration
@EnableConfigurationProperties(NotificationPushProperties.class)
class NotificationPushConfig {
}
