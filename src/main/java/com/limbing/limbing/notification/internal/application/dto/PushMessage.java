package com.limbing.limbing.notification.internal.application.dto;

import java.util.Map;

/** 렌더링된 푸시 한 건. data 는 앱 딥링크용 문자열 맵이며 null 값은 들어 있지 않다. */
public record PushMessage(String title, String body, Map<String, String> data) {

    public PushMessage {
        data = Map.copyOf(data);
    }
}
