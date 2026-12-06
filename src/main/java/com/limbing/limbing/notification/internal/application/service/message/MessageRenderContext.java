package com.limbing.limbing.notification.internal.application.service.message;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import com.limbing.limbing.translation.SupportedLanguage;

/**
 * [INTERNAL] 알림 한 건의 문구 변수를 만들 때 쓰는 언어·카탈로그·행위자/크루 이름 조회.
 *
 * <p>이름 조회를 함수로 받는다 — 푸시는 한 건씩 조회하고, 목록은 미리 한 번에 모아 둔 맵에서 꺼낸다.
 */
public final class MessageRenderContext {

    private final NotificationMessageCatalog catalog;
    private final SupportedLanguage language;
    private final Function<Long, Optional<String>> actorNicknames;
    private final Function<Long, Optional<String>> crewNames;

    public MessageRenderContext(NotificationMessageCatalog catalog, SupportedLanguage language,
                                Function<Long, Optional<String>> actorNicknames,
                                Function<Long, Optional<String>> crewNames) {
        this.catalog = catalog;
        this.language = language;
        this.actorNicknames = actorNicknames;
        this.crewNames = crewNames;
    }

    public SupportedLanguage language() {
        return language;
    }

    public String text(String key) {
        return catalog.format(language, key, Map.of());
    }

    public String format(String key, Map<String, Object> arguments) {
        return catalog.format(language, key, arguments);
    }

    /** 카탈로그에 없는 값(새 티어·보드 코드 등)은 원문을 그대로 쓴다 — 문구 때문에 발송이 막히면 안 된다. */
    public String labelOr(String key, String raw) {
        return catalog.contains(language, key) ? text(key) : raw;
    }

    public Optional<String> actorNickname(Long actorUserId) {
        return actorUserId == null ? Optional.empty() : actorNicknames.apply(actorUserId);
    }

    public Optional<String> crewName(Long crewId) {
        return crewId == null ? Optional.empty() : crewNames.apply(crewId);
    }
}
