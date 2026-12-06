package com.limbing.limbing.notification.internal.application.service.message;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/** [INTERNAL] 좋아요·댓글·답글·팔로우 — 행위자 닉네임만 쓴다. */
@Component
class SocialMessageVariables implements NotificationMessageVariables {

    @Override
    public Set<NotificationType> types() {
        return EnumSet.of(NotificationType.RECORD_LIKED, NotificationType.COMMENT_LIKED,
                NotificationType.COMMENT_CREATED, NotificationType.REPLY_CREATED, NotificationType.USER_FOLLOWED);
    }

    @Override
    public Map<String, Object> of(Notification notification, MessageRenderContext context) {
        return new MessageArguments().put("actor", MessageSubjects.actor(notification, context)).build();
    }
}
