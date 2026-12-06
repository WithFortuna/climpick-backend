package com.limbing.limbing.notification.internal.application.service;

import org.springframework.stereotype.Component;

import com.limbing.limbing.notification.internal.application.service.message.NotificationMessageCatalog;
import com.limbing.limbing.translation.SupportedLanguage;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 알림 문구 언어. 사용자가 저장한 언어 → 요청 언어(Accept-Language) → 기본 언어(KO) 순이다.
 *
 * <p>저장한 언어가 먼저다 — 미설정(NULL)일 때만 요청 언어로 폴백한다는 규칙(V63)을 따른다. 저장한 언어를 서버가
 * 아직 지원하지 않아도 요청 언어로 내려간다. 푸시는 요청이 없으므로 저장한 언어와 기본 언어만 본다.
 */
@Component
@RequiredArgsConstructor
class NotificationLanguageResolver {

    private final UserApi userApi;

    SupportedLanguage resolve(Long userId) {
        return resolve(userId, null);
    }

    SupportedLanguage resolve(Long userId, String acceptLanguage) {
        return userApi.getLanguageTag(userId)
                .flatMap(SupportedLanguage::lookup)
                .or(() -> SupportedLanguage.lookup(acceptLanguage))
                .orElse(NotificationMessageCatalog.DEFAULT_LANGUAGE);
    }
}
