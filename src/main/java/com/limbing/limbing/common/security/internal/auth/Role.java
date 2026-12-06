package com.limbing.limbing.common.security.internal.auth;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum Role {
    TEMP("ROLE_TEMP"),
    USER("ROLE_USER"),
    ADMIN("ROLE_ADMIN"),
    ;

    private final String key;
}
