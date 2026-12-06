package com.limbing.limbing.notification.internal.application.service.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.translation.SupportedLanguage;

@DisplayName("NotificationMessageCatalog 단위 테스트")
class NotificationMessageCatalogTest {

    private static final String TEST_LOCATION = "messages/catalog-test";

    @Test
    @DisplayName("운영 카탈로그는 한국어 문구를 UTF-8 로 읽는다")
    void shouldReadKoreanAsUtf8_whenDefaultCatalogLoaded() {
        // given
        NotificationMessageCatalog catalog = new NotificationMessageCatalog();

        // when
        String text = catalog.format(SupportedLanguage.KO, "fallback.actor", Map.of());

        // then
        assertThat(text).isEqualTo("알 수 없는 사용자");
    }

    @Test
    @DisplayName("운영 카탈로그의 모든 언어는 한국어와 같은 키 집합을 갖는다")
    void shouldHaveSameKeysAsDefault_forEveryLanguageInDefaultCatalog() {
        // given
        NotificationMessageCatalog catalog = new NotificationMessageCatalog();

        // when / then
        assertThat(catalog.languages()).containsExactlyInAnyOrder(SupportedLanguage.values());
        for (SupportedLanguage language : catalog.languages()) {
            assertThat(catalog.keys(language)).as(language.name())
                    .containsExactlyInAnyOrderElementsOf(catalog.keys(NotificationMessageCatalog.DEFAULT_LANGUAGE));
        }
    }

    @Test
    @DisplayName("요청 언어에 키가 있으면 그 언어 문구를 그 언어의 복수형 규칙으로 포맷한다")
    void shouldFormatWithLanguagePluralRules_whenKeyExistsInLanguage() {
        // given
        NotificationMessageCatalog catalog = new NotificationMessageCatalog(TEST_LOCATION);

        // when
        String greeting = catalog.format(SupportedLanguage.EN, "greeting", Map.of("name", "Panda"));
        String one = catalog.format(SupportedLanguage.EN, "items", Map.of("count", 1));
        String many = catalog.format(SupportedLanguage.EN, "items", Map.of("count", 3));

        // then
        assertThat(greeting).isEqualTo("Hello, Panda");
        assertThat(one).isEqualTo("1 item");
        assertThat(many).isEqualTo("3 items");
    }

    @Test
    @DisplayName("요청 언어에 키가 없으면 기본 언어(KO) 문구로 내려간다")
    void shouldFallBackToDefaultLanguage_whenKeyMissingInLanguage() {
        // given
        NotificationMessageCatalog catalog = new NotificationMessageCatalog(TEST_LOCATION);

        // when
        String text = catalog.format(SupportedLanguage.EN, "only.default", Map.of());

        // then
        assertThat(text).isEqualTo("기본 언어에만 있는 문구");
        assertThat(catalog.contains(SupportedLanguage.EN, "only.default")).isTrue();
        assertThat(catalog.contains(SupportedLanguage.EN, "nowhere")).isFalse();
    }

    @Test
    @DisplayName("문법이 틀린 문구가 있으면 생성(기동)이 실패하고 키를 알려 준다")
    void shouldFailToLoad_whenPatternInvalid() {
        // when & then
        assertThatThrownBy(() -> new NotificationMessageCatalog("messages/catalog-invalid"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("broken");
    }

    @Test
    @DisplayName("기본 언어 파일이 없으면 생성(기동)이 실패한다")
    void shouldFailToLoad_whenDefaultLanguageFileMissing() {
        // when & then
        assertThatThrownBy(() -> new NotificationMessageCatalog("messages/nowhere"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("기본 언어에 없는 필수 키가 있으면 빠진 키를 모두 알려 주며 실패한다")
    void shouldListMissingKeys_whenRequiredKeysAbsentInDefaultLanguage() {
        // given
        NotificationMessageCatalog catalog = new NotificationMessageCatalog(TEST_LOCATION);

        // when & then
        assertThatThrownBy(() -> catalog.requireKeys(List.of("greeting", "missing.b", "missing.a")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("[missing.a, missing.b]");
    }
}
