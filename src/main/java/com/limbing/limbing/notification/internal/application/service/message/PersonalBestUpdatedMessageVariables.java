package com.limbing.limbing.notification.internal.application.service.message;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/** [INTERNAL] 개인 최고 난이도 갱신. */
@Component
class PersonalBestUpdatedMessageVariables implements NotificationMessageVariables {

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.PERSONAL_BEST_UPDATED);
    }

    @Override
    public Map<String, Object> of(Notification notification, MessageRenderContext context) {
        return new MessageArguments().optional("difficulty", notification.getPayload().get("difficultyName")).build();
    }
}
