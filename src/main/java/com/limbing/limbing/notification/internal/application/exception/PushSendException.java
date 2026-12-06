package com.limbing.limbing.notification.internal.application.exception;

/** FCM 호출 자체가 실패했을 때. 토큰 단위 실패는 여기 해당하지 않는다. */
public class PushSendException extends RuntimeException {

    public PushSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
