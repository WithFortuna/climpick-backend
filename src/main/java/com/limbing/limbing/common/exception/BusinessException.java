package com.limbing.limbing.common.exception;

public class BusinessException extends RuntimeException {
    private final ErrorType errorType;

    public BusinessException(ErrorType errorType) {
        super(errorType.message());
        this.errorType = errorType;
    }

    public BusinessException(ErrorType errorType, Throwable cause) {
        super(errorType.message(), cause);
        this.errorType = errorType;
    }

    public ErrorType errorType() {
        return errorType;
    }
}
