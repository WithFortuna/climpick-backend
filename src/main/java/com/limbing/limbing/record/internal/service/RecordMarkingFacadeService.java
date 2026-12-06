package com.limbing.limbing.record.internal.service;

import java.time.Duration;

import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 영상 후처리 결과 반영의 트랜잭션 바깥 계층. 세션 수정과 겹쳐 롤백된 반영을 그 자리에서 다시 시도한다.
 *
 * <p>트랜잭션을 열지 않는다. 열면 안쪽 서비스가 합류해 커밋이 이 프록시 밖으로 밀려나고, 재시도가 롤백된 같은 트랜잭션에서 돈다.
 * 재시도마다 기록을 새로 읽으므로 먼저 커밋한 세션 수정(등반일 이동 등) 위에 반영된다.
 *
 * <p>여기서 끝내는 이유: 예외를 리스너로 올리면 완료 반영은 다운로드·트랜스코딩·업로드까지 통째로 다시 돌고, 재시도가 소진되면
 * 멀쩡한 영상이 DLQ 에서 FAILED 가 된다. DLQ 리스너는 requeue 하지 않아 실패 반영이 한 번 롤백되면 기록이 PROCESSING 에 남는다.
 */
@Service
@RequiredArgsConstructor
public class RecordMarkingFacadeService {

    // 세션 수정은 사람이 누르는 요청이라 겹침이 연달아 나지 않는다. 몇 번이면 충분하다.
    private static final RetryTemplate SESSION_CONFLICT_RETRY = new RetryTemplate(RetryPolicy.builder()
            .includes(ConcurrencyFailureException.class)
            .maxRetries(3)
            .delay(Duration.ofMillis(100))
            .multiplier(2.0)
            .jitter(Duration.ofMillis(50))
            .build());

    private final RecordMarkingService recordMarkingService;

    public void markCompleted(Long recordId, String videoUrl, String thumbnailUrl) {
        SESSION_CONFLICT_RETRY.invoke(() -> recordMarkingService.markCompleted(recordId, videoUrl, thumbnailUrl));
    }

    public void markFailedIfProcessing(Long recordId) {
        SESSION_CONFLICT_RETRY.invoke(() -> recordMarkingService.markFailedIfProcessing(recordId));
    }
}
