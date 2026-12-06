package com.limbing.limbing.common.web.idempotency;

import org.springframework.http.HttpStatus;

import com.limbing.limbing.common.exception.ErrorType;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public enum IdempotencyErrorType implements ErrorType {

    IDEMPOTENCY_KEY_REQUIRED(
            HttpStatus.BAD_REQUEST,
            "IDEMPOTENCY_KEY_REQUIRED",
            "Idempotency-Key header is required for this request"
    ),
    IDEMPOTENCY_KEY_INVALID(
            HttpStatus.BAD_REQUEST,
            "IDEMPOTENCY_KEY_INVALID",
            "Idempotency-Key must be 1~64 characters of [A-Za-z0-9._:-]"
    ),
    /** 같은 키의 최초 요청이 아직 처리 중이다. 잠시 뒤 같은 키로 다시 보내면 저장된 응답을 받는다. */
    IDEMPOTENT_REQUEST_IN_PROGRESS(
            HttpStatus.CONFLICT,
            "IDEMPOTENT_REQUEST_IN_PROGRESS",
            "A request with the same Idempotency-Key is still being processed"
    ),
    /** 지문은 JSON 본문이나 빈 본문만 만든다. multipart·폼 본문은 키를 선점하지 못했으니 멱등이 보장되지 않는다. */
    IDEMPOTENCY_UNSUPPORTED_MEDIA_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            "IDEMPOTENCY_UNSUPPORTED_MEDIA_TYPE",
            "Idempotency-Key is supported only for JSON or empty request bodies"
    ),
    /** 같은 키를 다른 요청(다른 경로·본문)에 다시 썼다. 클라이언트 버그이므로 조용히 재생하지 않는다. */
    IDEMPOTENCY_KEY_REUSED(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "IDEMPOTENCY_KEY_REUSED",
            "Idempotency-Key was already used for a different request"
    ),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;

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
