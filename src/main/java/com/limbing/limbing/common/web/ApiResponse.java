package com.limbing.limbing.common.web;

import com.limbing.limbing.common.exception.ErrorType;

public record ApiResponse<T>(
        boolean success,
        String code,
        String message,
        T data
) {
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, "SUCCESS", "OK", data);
    }

    public static ApiResponse<Void> error(ErrorType errorType) {
        return error(errorType.code(), errorType.message());
    }

    public static ApiResponse<Void> error(String code, String message) {
        return new ApiResponse<>(false, code, message, null);
    }
}
