package com.limbing.limbing.notification.internal.domain;

/** 알림 설정의 카테고리 스위치 단위. OFF 면 해당 카테고리의 알림을 생성하지 않는다. */
public enum NotificationCategory {
    LIKE,
    COMMENT,
    FOLLOW,
    CREW,
    ACHIEVEMENT,
    CONTEST
}
