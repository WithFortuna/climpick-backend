package com.limbing.limbing.notification.internal.application.service.message;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;

/** [INTERNAL] 세그먼트 보드 TOP3 진입. Champion 은 난이도 표기를, 순위가 있으면 순위를 붙인다. */
@Component
class SegmentTop3EnteredMessageVariables implements NotificationMessageVariables {

    private static final String COLOR_NAMING = "COLOR";

    @Override
    public Set<NotificationType> types() {
        return Set.of(NotificationType.SEGMENT_TOP3_ENTERED);
    }

    @Override
    public Map<String, Object> of(Notification notification, MessageRenderContext context) {
        Map<String, String> payload = notification.getPayload();
        String board = payload.get("board");
        String periodType = payload.get("periodType");
        return new MessageArguments()
                .put("gymName", payload.getOrDefault("gymName", context.text("fallback.gym")))
                .put("board", board == null ? context.text("fallback.board") : context.labelOr("label.board." + board, board))
                .optional("period", periodType == null ? null : context.labelOr("label.period." + periodType, periodType))
                .optional("difficulty", difficultyOf(payload, context))
                .optional("rank", payload.get("rank"))
                .build();
    }

    /** 색 난이도는 색 코드(RED 등)라 그 언어의 색 이름으로 바꾸고, 라벨 난이도(V5 등)는 그대로 쓴다. */
    private static String difficultyOf(Map<String, String> payload, MessageRenderContext context) {
        String name = payload.get("difficultyName");
        if (name == null) {
            return null;
        }
        return COLOR_NAMING.equals(payload.get("difficultyNamingType"))
                ? context.labelOr("label.color." + name, name)
                : name;
    }
}
