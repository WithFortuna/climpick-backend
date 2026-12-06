package com.limbing.limbing.notification.internal.application.service.message;

import java.util.Map;
import java.util.Set;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/**
 * [INTERNAL] 알림 유형별 문구 변수. 카탈로그의 {@code {type}.title}·{@code {type}.body} 가 참조하는 인자를 모두 채운다.
 *
 * <p>값이 없는 인자도 빈 문자열로 넣는다 — ICU 는 빠진 인자를 {@code {이름}} 으로 그대로 찍는다.
 */
public interface NotificationMessageVariables {

    Set<NotificationType> types();

    Map<String, Object> of(Notification notification, MessageRenderContext context);
}
