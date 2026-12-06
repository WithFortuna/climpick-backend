package com.limbing.video.core.failure;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.exception.SdkServiceException;

/**
 * [video-core] 후처리 실패 중 일시적이라 재시도할 가치가 있는 것을 가린다 — 앱과 워커가 공유하는 공통 규칙.
 *
 * <p>앱은 여기에 DB 일시 장애를, 워커는 브로커(AMQP) 일시 장애를 더해 쓴다.
 * {@link VideoProcessingException}(영상 결함·ffmpeg 실패)은 재시도 대상이 아니다.
 */
public final class VideoFailureClassification {

    /**
     * 재시도 가치가 있는 예외(하위 타입 포함).
     * - {@link IOException}/{@link UncheckedIOException}: 임시 파일·네트워크 IO 실패
     * - {@link SdkClientException}: S3 클라이언트 측(연결/타임아웃) 실패
     */
    private static final List<Class<? extends Throwable>> RETRYABLE = List.of(
            IOException.class,
            UncheckedIOException.class,
            SdkClientException.class
    );

    private VideoFailureClassification() {
    }

    /** cause 체인 전체를 보고, 하나라도 공통 재시도 대상이면 true. */
    public static boolean isRetryable(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (isRetryableType(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean isRetryableType(Throwable error) {
        for (Class<? extends Throwable> type : RETRYABLE) {
            if (type.isInstance(error)) {
                return true;
            }
        }
        // S3 서버 측 오류는 5xx/스로틀링만 일시 장애로 본다(4xx — NoSuchKey 등 — 는 영구 실패).
        if (error instanceof SdkServiceException serviceException) {
            return serviceException.statusCode() >= 500 || serviceException.isThrottlingException();
        }
        return false;
    }
}
