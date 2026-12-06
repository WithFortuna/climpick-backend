package com.limbing.limbing.common.web.idempotency;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/**
 * [INTERNAL] 보관 기간이 지난 멱등키를 지운다. 지운 뒤 같은 키의 재전송은 새 요청으로 처리된다 —
 * 클라이언트 재시도는 분 단위 안에 끝나므로 기본 24시간이면 충분하다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class IdempotencyKeyPurgeScheduler {

    /** 한 번의 실행에서 지우는 배치 수 상한. 폭주한 테이블도 한 실행에 다 지우지 않고 다음 실행으로 넘긴다. */
    private static final int MAX_BATCHES_PER_RUN = 100;

    private final IdempotencyKeyStore store;
    private final IdempotencyProperties properties;

    // 두 인스턴스가 같은 행을 집어도 DELETE 라 정합성 문제는 없지만, 락 대기만 늘어 분산 락으로 직렬화한다.
    @Scheduled(fixedDelayString = "${idempotency.purge-interval-ms:3600000}")
    @SchedulerLock(name = "idempotency-key-purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void purgeExpiredKeys() {
        Instant cutoff = Instant.now().minus(properties.retention());
        int total = 0;
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            int deleted = store.purgeCreatedBefore(cutoff, properties.purgeBatchSize());
            total += deleted;
            if (deleted < properties.purgeBatchSize()) {
                break;
            }
        }
        if (total > 0) {
            log.info("[idempotency] purged {} expired keys (created before {})", total, cutoff);
        }
    }
}
