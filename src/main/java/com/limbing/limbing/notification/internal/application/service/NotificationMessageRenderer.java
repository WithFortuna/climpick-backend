package com.limbing.limbing.notification.internal.application.service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.limbing.limbing.crew.CrewApi;
import com.limbing.limbing.crew.CrewResponse;
import com.limbing.limbing.notification.internal.application.dto.NotificationText;
import com.limbing.limbing.notification.internal.application.dto.PushMessage;
import com.limbing.limbing.notification.internal.application.service.message.MessageRenderContext;
import com.limbing.limbing.notification.internal.application.service.message.NotificationMessageCatalog;
import com.limbing.limbing.notification.internal.application.service.message.NotificationMessageVariables;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;
import com.limbing.limbing.translation.SupportedLanguage;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserResponse;

/**
 * [INTERNAL] 알림 → 제목·본문(푸시·알림 목록 공통)과 푸시 data 렌더링. 문구는 카탈로그에, 유형별 인자는
 * {@link NotificationMessageVariables} 에 있고 여기서는 둘을 이어 붙인다. 닉네임·크루명은 스냅샷이 없어 렌더링
 * 시점의 값을 쓴다.
 */
@Component
class NotificationMessageRenderer {

    static final String BUNDLE_BODY_KEY = "bundle.body";

    private final NotificationMessageCatalog catalog;
    private final Map<NotificationType, NotificationMessageVariables> variablesByType;
    private final NotificationLanguageResolver languageResolver;
    private final UserApi userApi;
    private final CrewApi crewApi;

    /** 문구나 인자가 빠진 유형이 있으면 기동을 막는다 — 빠진 유형은 그 알림이 처음 나갈 때에야 드러난다. */
    NotificationMessageRenderer(NotificationMessageCatalog catalog, List<NotificationMessageVariables> variables,
                                NotificationLanguageResolver languageResolver, UserApi userApi, CrewApi crewApi) {
        this.catalog = catalog;
        this.variablesByType = indexByType(variables);
        this.languageResolver = languageResolver;
        this.userApi = userApi;
        this.crewApi = crewApi;
        catalog.requireKeys(requiredKeys());
    }

    PushMessage render(Notification notification) {
        return render(notification, 1);
    }

    /**
     * 수신자의 언어로 렌더링한다. 묶음이면 대표 알림의 문구 끝에 나머지 건수를 붙인다. 대표는 호출 측이 우선순위로 고른다.
     * 이름은 한 건씩 조회한다 — 푸시는 한 번에 한 건이다.
     */
    PushMessage render(Notification representative, int bundleSize) {
        SupportedLanguage language = languageResolver.resolve(representative.getRecipientUserId());
        MessageRenderContext context = new MessageRenderContext(catalog, language, this::actorNickname, this::crewName);
        NotificationText text = compose(representative, bundleSize, context);
        return new PushMessage(text.title(), text.body(), dataOf(representative));
    }

    /** 알림 목록용. 이름은 호출 측이 페이지 단위로 한 번에 모아 넘긴다(행마다 조회하지 않는다). */
    NotificationText renderText(Notification notification, SupportedLanguage language,
                                Map<Long, String> actorNicknames, Map<Long, String> crewNames) {
        MessageRenderContext context = new MessageRenderContext(catalog, language,
                id -> Optional.ofNullable(actorNicknames.get(id)), id -> Optional.ofNullable(crewNames.get(id)));
        return compose(notification, 1, context);
    }

    private NotificationText compose(Notification notification, int bundleSize, MessageRenderContext context) {
        SupportedLanguage language = context.language();
        NotificationType type = notification.getType();
        Map<String, Object> arguments = variablesByType.get(type).of(notification, context);
        String title = catalog.format(language, titleKey(type), arguments);
        String body = catalog.format(language, bodyKey(type), arguments);
        String bundled = catalog.format(language, BUNDLE_BODY_KEY, Map.of("body", body, "others", bundleSize - 1));
        return new NotificationText(title, bundled);
    }

    static String titleKey(NotificationType type) {
        return type.name() + ".title";
    }

    static String bodyKey(NotificationType type) {
        return type.name() + ".body";
    }

    private static Map<NotificationType, NotificationMessageVariables> indexByType(
            List<NotificationMessageVariables> variables) {
        Map<NotificationType, NotificationMessageVariables> byType = new EnumMap<>(NotificationType.class);
        for (NotificationMessageVariables candidate : variables) {
            for (NotificationType type : candidate.types()) {
                NotificationMessageVariables previous = byType.putIfAbsent(type, candidate);
                if (previous != null) {
                    throw new IllegalStateException("notification message variables duplicated for " + type + ": "
                            + previous.getClass().getSimpleName() + ", " + candidate.getClass().getSimpleName());
                }
            }
        }
        List<NotificationType> missing = new ArrayList<>();
        for (NotificationType type : NotificationType.values()) {
            if (!byType.containsKey(type)) {
                missing.add(type);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("notification message variables missing for " + missing);
        }
        return byType;
    }

    private static List<String> requiredKeys() {
        List<String> keys = new ArrayList<>(List.of(BUNDLE_BODY_KEY, "fallback.actor", "fallback.crew"));
        for (NotificationType type : NotificationType.values()) {
            keys.add(titleKey(type));
            keys.add(bodyKey(type));
        }
        return keys;
    }

    private Optional<String> actorNickname(Long actorUserId) {
        return userApi.getUsersByIds(List.of(actorUserId)).stream()
                .findFirst()
                .map(UserResponse::nickname);
    }

    private Optional<String> crewName(Long crewId) {
        return crewApi.findByIdOptional(crewId).map(CrewResponse::name);
    }

    /**
     * FCM data 는 문자열 맵만 받고 null 값을 거부한다. 없는 참조는 키를 넣지 않는다.
     * payload 는 뒤에 넣고 이미 있는 키를 덮지 않는다 — 앱 라우팅이 기대는 type·참조 ID 를 payload 가 바꾸면 안 된다.
     */
    private static Map<String, String> dataOf(Notification notification) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", notification.getType().name());
        putIfPresent(data, "notificationId", notification.getId());
        putIfPresent(data, "recordId", notification.getRecordId());
        putIfPresent(data, "commentId", notification.getCommentId());
        putIfPresent(data, "crewId", notification.getCrewId());
        putIfPresent(data, "contestRoundId", notification.getContestRoundId());
        notification.getPayload().forEach(data::putIfAbsent);
        return data;
    }

    private static void putIfPresent(Map<String, String> data, String key, Long value) {
        if (value != null) {
            data.put(key, String.valueOf(value));
        }
    }
}
