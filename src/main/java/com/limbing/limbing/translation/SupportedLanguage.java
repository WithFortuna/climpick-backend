package com.limbing.limbing.translation;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Locale.LanguageRange;
import java.util.Optional;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 번역본을 만들어 두는 언어. content_translation.target_lang 에는 이 enum 의 이름(KO, EN)이
 * 다른 enum 컬럼과 같은 방식({@code @Enumerated(STRING)})으로 들어간다.
 *
 * <p>태그는 지역 없는 가장 일반적인 형태로 둔다. RFC 4647 lookup 은 요청 쪽 태그만 오른쪽부터 잘라 가며
 * 맞추고 지원 목록 쪽은 자르지 않아서, 여기에 {@code ko-KR} 을 두면 {@code ko} 를 보낸 사용자가 매칭되지 않는다.
 */
@RequiredArgsConstructor
public enum SupportedLanguage {
    KO("ko"),
    EN("en");

    private static final List<String> TAGS = Arrays.stream(values()).map(SupportedLanguage::tag).toList();

    private final String tag;

    /** BCP-47 정규형 태그. 사용자 태그·Accept-Language 와 맞춰 보는 매칭 기준이자 번역 API 에 넘길 값이다. */
    public String tag() {
        return tag;
    }

    /**
     * BCP-47 태그 하나, 또는 Accept-Language 형식의 우선순위 목록을 RFC 4647 lookup 으로 지원 언어에 맞춘다.
     * {@code ko-KR} 은 {@code KO} 로, {@code en-UK} 처럼 지역이 틀린 태그도 {@code EN} 으로 접힌다.
     *
     * <p>어느 지원 언어에도 닿지 않거나 파싱할 수 없는 입력이면 empty 다 — Accept-Language 는 검증되지 않은
     * 외부 입력이라 예외를 밖으로 내지 않는다. 기본 언어로의 폴백은 호출자가 정한다.
     */
    public static Optional<SupportedLanguage> lookup(String languageRanges) {
        if (languageRanges == null || languageRanges.isBlank()) {
            return Optional.empty();
        }
        String matched;
        try {
            matched = Locale.lookupTag(LanguageRange.parse(languageRanges), TAGS);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (matched == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(language -> language.tag.equalsIgnoreCase(matched))
                .findFirst();
    }
}
