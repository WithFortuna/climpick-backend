package com.limbing.limbing.notification.internal.application.service.message;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.ibm.icu.text.MessageFormat;
import com.ibm.icu.util.ULocale;
import com.limbing.limbing.translation.SupportedLanguage;

/**
 * [INTERNAL] 알림 문구 카탈로그. 언어마다 {@code messages/notification_{tag}.properties} 를 읽는다.
 *
 * <p>{@code ResourceBundle} 을 쓰지 않는다 — JVM 기본 로케일을 거쳐 기본 파일로 가는 폴백이라 같은 키가 호스트마다
 * 다르게 풀릴 수 있다. 언어별 파일을 직접 읽고, 키가 없으면 기본 언어(KO)로만 내려간다. {@code Properties.load(InputStream)}
 * 은 ISO-8859-1 로 읽어 한글이 깨지므로 UTF-8 Reader 로 읽는다.
 */
@Component
public class NotificationMessageCatalog {

    public static final SupportedLanguage DEFAULT_LANGUAGE = SupportedLanguage.KO;
    static final String DEFAULT_LOCATION = "messages/notification";

    private final Map<SupportedLanguage, Map<String, String>> patternsByLanguage;

    public NotificationMessageCatalog() {
        this(DEFAULT_LOCATION);
    }

    /** 문법이 틀린 문구가 하나라도 있으면 기동을 막는다 — 틀린 문구는 그 유형의 발송 때에야 드러난다. */
    NotificationMessageCatalog(String location) {
        Map<SupportedLanguage, Map<String, String>> loaded = new EnumMap<>(SupportedLanguage.class);
        for (SupportedLanguage language : SupportedLanguage.values()) {
            read(location + "_" + language.tag() + ".properties").ifPresent(patterns -> loaded.put(language, patterns));
        }
        if (!loaded.containsKey(DEFAULT_LANGUAGE)) {
            throw new IllegalStateException("default notification catalog missing: " + location);
        }
        loaded.forEach((language, patterns) -> patterns.forEach((key, pattern) -> parse(language, key, pattern)));
        this.patternsByLanguage = Collections.unmodifiableMap(loaded);
    }

    /**
     * 그 언어에 키가 없으면 기본 언어의 문구를 그 언어의 복수형 규칙으로 포맷한다.
     *
     * <p>{@link MessageFormat} 은 스레드 안전하지 않아 공유하지 않고 호출마다 만든다. 패턴이 참조하는 인자가 빠지면
     * ICU 는 예외 없이 {@code {이름}} 을 그대로 찍으므로, 호출자가 모든 인자를 채운다.
     */
    public String format(SupportedLanguage language, String key, Map<String, Object> arguments) {
        SupportedLanguage resolved = languageHaving(language, key)
                .orElseThrow(() -> new IllegalArgumentException("notification message key missing: " + key));
        String pattern = patternsByLanguage.get(resolved).get(key);
        return new MessageFormat(pattern, ULocale.forLanguageTag(resolved.tag())).format(arguments);
    }

    public boolean contains(SupportedLanguage language, String key) {
        return languageHaving(language, key).isPresent();
    }

    /** 기본 언어에 없는 키가 있으면 기동을 막는다. 다른 언어는 키별로 기본 언어로 내려가므로 여기서 보지 않는다. */
    public void requireKeys(Collection<String> keys) {
        Map<String, String> defaults = patternsByLanguage.get(DEFAULT_LANGUAGE);
        List<String> missing = keys.stream().filter(key -> !defaults.containsKey(key)).sorted().toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("notification message keys missing in " + DEFAULT_LANGUAGE + ": " + missing);
        }
    }

    Set<SupportedLanguage> languages() {
        return patternsByLanguage.keySet();
    }

    Set<String> keys(SupportedLanguage language) {
        return patternsByLanguage.getOrDefault(language, Map.of()).keySet();
    }

    private Optional<SupportedLanguage> languageHaving(SupportedLanguage language, String key) {
        if (patternsByLanguage.getOrDefault(language, Map.of()).containsKey(key)) {
            return Optional.of(language);
        }
        return patternsByLanguage.get(DEFAULT_LANGUAGE).containsKey(key) ? Optional.of(DEFAULT_LANGUAGE) : Optional.empty();
    }

    private static Optional<Map<String, String>> read(String resource) {
        InputStream in = NotificationMessageCatalog.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) {
            return Optional.empty();
        }
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            Properties properties = new Properties();
            properties.load(reader);
            Map<String, String> patterns = new HashMap<>();
            properties.stringPropertyNames().forEach(key -> patterns.put(key, properties.getProperty(key)));
            return Optional.of(Map.copyOf(patterns));
        } catch (IOException e) {
            throw new IllegalStateException("failed to read notification catalog: " + resource, e);
        }
    }

    private static void parse(SupportedLanguage language, String key, String pattern) {
        try {
            new MessageFormat(pattern, ULocale.forLanguageTag(language.tag()));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("invalid notification message: " + language + " " + key, e);
        }
    }
}
