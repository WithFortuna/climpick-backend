package com.limbing.limbing.notification.internal.application.service.message;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/**
 * [INTERNAL] 화제의 클라이머 회차 알림. 순위·남은 시간·투표 주 라벨은 발송 시점 값이라 payload 에 저장된 것을 쓴다.
 * 순위와 주차는 select 키워드로 쓰므로 문자열 그대로 넘긴다.
 */
@Component
class ContestMessageVariables implements NotificationMessageVariables {

    @Override
    public Set<NotificationType> types() {
        return EnumSet.of(NotificationType.CONTEST_VOTING_STARTED, NotificationType.CONTEST_VOTING_ENDING_SOON,
                NotificationType.CONTEST_RESULT_ANNOUNCED, NotificationType.CONTEST_AWARDED,
                NotificationType.CONTEST_ENTRY_EXCLUDED, NotificationType.CONTEST_RECRUITMENT_ENDING_SOON);
    }

    @Override
    public Map<String, Object> of(Notification notification, MessageRenderContext context) {
        Map<String, String> payload = notification.getPayload();
        return new MessageArguments()
                .optional("rank", payload.get("rank"))
                .optional("hoursLeft", payload.get("hoursLeft"))
                .optional("month", payload.get("month"))
                .optional("weekOfMonth", payload.get("weekOfMonth"))
                .build();
    }
}
