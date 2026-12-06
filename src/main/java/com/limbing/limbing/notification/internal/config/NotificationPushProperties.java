package com.limbing.limbing.notification.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param enabled            FCM 발송 스위치. false 면 FirebaseApp 을 만들지 않는다
 * @param dataMessageEnabled 화면에 띄우지 않는 데이터 전용 메시지(승급 연출 신호) 스위치. {@code enabled} 가 true 일 때만 뜻이 있다
 */
@ConfigurationProperties(prefix = "notification.push")
public record NotificationPushProperties(
        boolean enabled,
        @DefaultValue("true") boolean dataMessageEnabled,
        Fcm fcm
) {
    /** credentials 는 서비스 계정 JSON 을 base64 로 인코딩한 문자열 또는 JSON 파일 경로. */
    public record Fcm(String credentials) {
    }
}
