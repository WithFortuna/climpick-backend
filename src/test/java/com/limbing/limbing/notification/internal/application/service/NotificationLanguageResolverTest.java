package com.limbing.limbing.notification.internal.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.translation.SupportedLanguage;
import com.limbing.limbing.user.UserApi;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationLanguageResolver 단위 테스트")
class NotificationLanguageResolverTest {

    private static final Long USER_ID = 1L;

    @Mock
    private UserApi userApi;

    @InjectMocks
    private NotificationLanguageResolver resolver;

    @Test
    @DisplayName("저장한 언어가 있으면 요청 언어보다 먼저 쓰고 지역 태그는 지원 언어로 접는다")
    void shouldPreferStoredLanguage_whenUserSavedOne() {
        // given
        given(userApi.getLanguageTag(USER_ID)).willReturn(Optional.of("en-US"));

        // when
        SupportedLanguage language = resolver.resolve(USER_ID, "ko-KR,ko;q=0.9");

        // then
        assertThat(language).isEqualTo(SupportedLanguage.EN);
    }

    @Test
    @DisplayName("저장한 언어가 없으면 요청 언어(Accept-Language)를 쓴다")
    void shouldUseAcceptLanguage_whenNoStoredLanguage() {
        // given
        given(userApi.getLanguageTag(USER_ID)).willReturn(Optional.empty());

        // when
        SupportedLanguage language = resolver.resolve(USER_ID, "en-GB,en;q=0.8");

        // then
        assertThat(language).isEqualTo(SupportedLanguage.EN);
    }

    @Test
    @DisplayName("저장한 언어를 서버가 지원하지 않으면 요청 언어로 내려간다")
    void shouldFallBackToAcceptLanguage_whenStoredLanguageUnsupported() {
        // given
        given(userApi.getLanguageTag(USER_ID)).willReturn(Optional.of("ja"));

        // when
        SupportedLanguage language = resolver.resolve(USER_ID, "en");

        // then
        assertThat(language).isEqualTo(SupportedLanguage.EN);
    }

    @Test
    @DisplayName("저장한 언어도 요청 언어도 없으면(푸시) 기본 언어 한국어다")
    void shouldUseDefaultLanguage_whenNothingResolves() {
        // given
        given(userApi.getLanguageTag(USER_ID)).willReturn(Optional.empty());

        // when
        SupportedLanguage language = resolver.resolve(USER_ID);

        // then
        assertThat(language).isEqualTo(SupportedLanguage.KO);
    }
}
