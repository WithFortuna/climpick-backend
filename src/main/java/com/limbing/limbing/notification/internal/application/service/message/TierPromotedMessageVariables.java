package com.limbing.limbing.notification.internal.application.service.message;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/** [INTERNAL] 티어 승급. 티어·디비전 코드를 그 언어의 이름으로 바꾼다. */
@Component
class TierPromotedMessageVariables implements NotificationMessageVariables {

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.TIER_PROMOTED);
    }

    @Override
    public Map<String, Object> of(Notification notification, MessageRenderContext context) {
        Map<String, String> payload = notification.getPayload();
        String tier = payload.get("tier");
        String division = payload.get("division");
        return new MessageArguments()
                .optional("tier", tier == null ? null : context.labelOr("label.tier." + tier, tier))
                .optional("division", division == null ? null : context.labelOr("label.division." + division, division))
                .build();
    }
}
