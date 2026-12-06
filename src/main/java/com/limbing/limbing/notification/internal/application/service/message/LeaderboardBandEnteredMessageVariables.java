package com.limbing.limbing.notification.internal.application.service.message;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/** [INTERNAL] 전체 리더보드 구간 진입. 구간은 select 키워드("1" = 1위 구간)로 쓰므로 문자열 그대로 넘긴다. */
@Component
class LeaderboardBandEnteredMessageVariables implements NotificationMessageVariables {

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.LEADERBOARD_BAND_ENTERED);
    }

    @Override
    public Map<String, Object> of(Notification notification, MessageRenderContext context) {
        Map<String, String> payload = notification.getPayload();
        return new MessageArguments()
                .optional("band", payload.get("band"))
                .optional("rank", payload.get("rank"))
                .build();
    }
}
