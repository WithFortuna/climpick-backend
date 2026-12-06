package com.limbing.limbing.notification.internal.application.exception;

import org.springframework.http.HttpStatus;

import com.limbing.limbing.common.exception.ErrorType;

public enum NotificationErrorType implements ErrorType {

    /** 타인의 알림도 존재를 노출하지 않기 위해 같은 코드로 감춘다. */
    NOTIFICATION_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "NOTIFICATION_NOT_FOUND",
        "Notification not found"
    ),
    NOTIFICATION_SETTINGS_EMPTY_UPDATE(
        HttpStatus.BAD_REQUEST,
        "NOTIFICATION_SETTINGS_EMPTY_UPDATE",
        "At least one setting field must be provided"
    ),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;

    NotificationErrorType(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }
}
