package com.limbing.limbing.notification.internal.application.service.message;

import com.limbing.limbing.notification.internal.domain.Notification;

/** [INTERNAL] 행위자·크루 이름. 탈퇴·익명화·삭제로 조회되지 않으면 카탈로그의 대체 표기를 쓴다. */
final class MessageSubjects {

    static final String FALLBACK_ACTOR = "fallback.actor";
    static final String FALLBACK_CREW = "fallback.crew";

    private MessageSubjects() {
    }

    static String actor(Notification notification, MessageRenderContext context) {
        return context.actorNickname(notification.getActorUserId())
                .orElseGet(() -> context.text(FALLBACK_ACTOR));
    }

    static String crew(Notification notification, MessageRenderContext context) {
        return context.crewName(notification.getCrewId())
                .orElseGet(() -> context.text(FALLBACK_CREW));
    }
}
