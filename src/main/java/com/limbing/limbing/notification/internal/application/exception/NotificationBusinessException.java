package com.limbing.limbing.notification.internal.application.exception;

import com.limbing.limbing.common.exception.BusinessException;

public class NotificationBusinessException extends BusinessException {

    public NotificationBusinessException(NotificationErrorType errorType) {
        super(errorType);
    }

    public NotificationBusinessException(NotificationErrorType errorType, Throwable cause) {
        super(errorType, cause);
    }
}
