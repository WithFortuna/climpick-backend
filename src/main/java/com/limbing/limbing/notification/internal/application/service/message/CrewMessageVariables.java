package com.limbing.limbing.notification.internal.application.service.message;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/** [INTERNAL] 크루 알림. 가입 신청만 신청자 닉네임을 쓰고, 승인·거절·강퇴는 행위자(리더)를 조회하지 않는다. */
@Component
class CrewMessageVariables implements NotificationMessageVariables {

    @Override
    public Set<NotificationType> types() {
        return EnumSet.of(NotificationType.CREW_JOIN_REQUESTED, NotificationType.CREW_APPLICATION_APPROVED,
                NotificationType.CREW_APPLICATION_REJECTED, NotificationType.CREW_MEMBER_EXPELLED);
    }

    @Override
    public Map<String, Object> of(Notification notification, MessageRenderContext context) {
        MessageArguments arguments = new MessageArguments().put("crew", MessageSubjects.crew(notification, context));
        if (notification.getType() == NotificationType.CREW_JOIN_REQUESTED) {
            arguments.put("actor", MessageSubjects.actor(notification, context));
        }
        return arguments.build();
    }
}
