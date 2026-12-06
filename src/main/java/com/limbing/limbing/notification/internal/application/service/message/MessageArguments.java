package com.limbing.limbing.notification.internal.application.service.message;

import java.util.HashMap;
import java.util.Map;

/** [INTERNAL] 문구 인자 모음. 선택 값은 {@code has<이름>} 플래그와 함께 넣어 카탈로그의 select 가 가지를 고르게 한다. */
final class MessageArguments {

    private final Map<String, Object> values = new HashMap<>();

    MessageArguments put(String name, String value) {
        values.put(name, value == null ? "" : value);
        return this;
    }

    /** select 는 문자열 키워드로 가지를 고르므로 플래그도 문자열("true"/"false")로 둔다. */
    MessageArguments optional(String name, String valueOrNull) {
        values.put("has" + Character.toUpperCase(name.charAt(0)) + name.substring(1),
                String.valueOf(valueOrNull != null));
        return put(name, valueOrNull);
    }

    Map<String, Object> build() {
        return Map.copyOf(values);
    }
}
