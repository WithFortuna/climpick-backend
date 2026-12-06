package com.limbing.limbing.notification.internal.application.dto;

/** [INTERNAL] 알림 한 건의 제목·본문. 푸시와 알림 목록이 같은 문구를 쓴다. */
public record NotificationText(String title, String body) {
}
