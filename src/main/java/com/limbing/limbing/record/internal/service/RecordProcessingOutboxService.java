package com.limbing.limbing.record.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.record.internal.domain.RecordProcessingOutbox;
import com.limbing.limbing.record.internal.domain.RecordProcessingOutboxStatus;
import com.limbing.limbing.record.internal.repository.RecordProcessingOutboxRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 영상 후처리 outbox 상태 관리 서비스.
 *
 * <p>적재는 confirm 트랜잭션에 참여해 상태 전이와 원자적으로 커밋되고,
 * 발행 상태 전이(claim/PUBLISHED/PENDING 복귀)는 sweeper·confirm 콜백에서 짧은 트랜잭션으로 처리한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecordProcessingOutboxService {

    private static final Duration STUCK_PUBLISHING_TIMEOUT = Duration.ofMinutes(2);

    private final RecordProcessingOutboxRepository outboxRepository;
    private final RecordMarkingService recordMarkingService;

    public record ClaimedOutbox(Long id, Long recordId, String objectKey) {
    }

    /** confirm 트랜잭션 안에서 호출되어 후처리 요청을 함께 커밋한다. */
    @Transactional
    public void enqueue(Long recordId, String objectKey) {
        outboxRepository.save(RecordProcessingOutbox.enqueue(recordId, objectKey));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<ClaimedOutbox> claimForPublish(int batchSize) {
        reapStuckPublishing(batchSize);

        List<RecordProcessingOutbox> pending = outboxRepository
                .claimByStatusSkipLocked(RecordProcessingOutboxStatus.PENDING.name(), batchSize);

        List<ClaimedOutbox> claimed = new ArrayList<>();
        for (RecordProcessingOutbox outbox : pending) {
            if (outbox.exceededMaxAttempts()) {
                failWithLimitExceeded(outbox);
                continue;
            }
            outbox.markPublishing();
            claimed.add(new ClaimedOutbox(outbox.getId(), outbox.getRecordId(), outbox.getObjectKey()));
        }
        return claimed;
    }

    /**
     * 발행 시도 상한 초과 — outbox 를 FAILED 로 마킹하고, 기록이 PROCESSING 에 고착되지 않도록
     * 기록도 FAILED 로 전이한다(재업로드/재처리 경로로 복구 가능).
     */
    private void failWithLimitExceeded(RecordProcessingOutbox outbox) {
        outbox.markFailed();
        recordMarkingService.markFailedIfProcessing(outbox.getRecordId());
        log.error("영상 후처리 outbox 발행 상한 초과로 FAILED 처리 — outboxId={}, recordId={}",
                outbox.getId(), outbox.getRecordId());
    }

    @Transactional
    public void markPublished(Long outboxId) {
        outboxRepository.findById(outboxId).ifPresent(RecordProcessingOutbox::markPublished);
    }

    /** nack/timeout/unroutable 시 — 다음 sweep 에서 재발행되도록 되돌린다. */
    @Transactional
    public void markPending(Long outboxId) {
        outboxRepository.findById(outboxId).ifPresent(RecordProcessingOutbox::markPending);
    }

    private void reapStuckPublishing(int batchSize) {
        Instant threshold = Instant.now().minus(STUCK_PUBLISHING_TIMEOUT);
        List<RecordProcessingOutbox> stuck = outboxRepository.claimStuckByStatusSkipLocked(
                RecordProcessingOutboxStatus.PUBLISHING.name(), threshold, batchSize);
        for (RecordProcessingOutbox outbox : stuck) {
            outbox.markPending();
            log.warn("영상 후처리 outbox stuck PUBLISHING 회수 → PENDING — outboxId={}", outbox.getId());
        }
    }
}
