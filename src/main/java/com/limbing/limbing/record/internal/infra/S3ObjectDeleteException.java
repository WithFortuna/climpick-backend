package com.limbing.limbing.record.internal.infra;

import java.util.Set;

import lombok.Getter;

/**
 * [INTERNAL] 다중 삭제(DeleteObjects) 응답의 객체별 오류. SDK 예외가 아니라 응답 본문에 실려 오므로 별도 예외로 올린다.
 *
 * <p>S3 가 객체별로 돌려주는 오류 코드 중 서버 측 일시 장애(InternalError, SlowDown 등)만 재시도 가치가 있다.
 * AccessDenied 같은 권한 오류는 다시 시도해도 같다.
 */
@Getter
public class S3ObjectDeleteException extends RuntimeException {

    /** S3 오류 코드 중 서버 측 일시 장애. 5xx 응답이 객체별 오류로 내려올 때 쓰는 코드들이다. */
    private static final Set<String> RETRYABLE_CODES = Set.of(
            "InternalError", "SlowDown", "ServiceUnavailable", "RequestTimeout", "503 SlowDown");

    private final String objectKey;
    private final String code;

    public S3ObjectDeleteException(String objectKey, String code, String message) {
        super("S3 객체 삭제 실패 — key=%s, code=%s, message=%s".formatted(objectKey, code, message));
        this.objectKey = objectKey;
        this.code = code;
    }

    public boolean isRetryable() {
        return code != null && RETRYABLE_CODES.contains(code);
    }
}
