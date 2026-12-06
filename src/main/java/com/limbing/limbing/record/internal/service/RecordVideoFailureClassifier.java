package com.limbing.limbing.record.internal.service;

import java.util.List;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;

import com.limbing.video.core.failure.VideoFailureClassification;

/**
 * [INTERNAL] 영상 후처리(·완료 반영) 실패의 재시도 가치를 분류한다.
 *
 * <p>일시적/인프라 장애만 재시도한다 — 네트워크·S3 순단은 {@link VideoFailureClassification}(워커와 공통),
 * DB 일시 장애는 여기서 더한다. 영상 자체 결함 같은 영구 실패는 재시도 없이 DLQ 로 격리한다.
 */
@Component
public class RecordVideoFailureClassifier {

    /** 후처리 결과 커밋 시 DB 일시 장애. 하위 타입도 포함된다. */
    private static final List<Class<? extends Throwable>> RETRYABLE_DB = List.of(
            TransientDataAccessException.class,
            RecoverableDataAccessException.class,
            DataAccessResourceFailureException.class,
            CannotCreateTransactionException.class
    );

    public boolean isRetryable(Throwable error) {
        if (VideoFailureClassification.isRetryable(error)) {
            return true;
        }
        Throwable current = error;
        while (current != null) {
            for (Class<? extends Throwable> type : RETRYABLE_DB) {
                if (type.isInstance(current)) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }
}
