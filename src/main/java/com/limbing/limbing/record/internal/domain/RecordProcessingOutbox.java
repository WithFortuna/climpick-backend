package com.limbing.limbing.record.internal.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [INTERNAL] 영상 후처리 작업 요청 outbox (Transactional Outbox).
 *
 * <p>업로드 확정(confirm) 트랜잭션 안에서 PENDING 으로 적재되어 상태 전이(PROCESSING)와 원자적으로 커밋된다.
 * sweeper 가 PENDING 건을 RabbitMQ 로 발행하고, publisher confirm 으로 PUBLISHED 를 마킹한다.
 * 발행 상태 전이(PENDING → PUBLISHING → PUBLISHED/FAILED)와 시도 횟수 규칙을 소유한다.
 */
@Entity
@Table(name = "record_processing_outbox")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecordProcessingOutbox {

    private static final int MAX_PUBLISH_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "outbox_id")
    private Long id;

    @Column(name = "record_id", nullable = false)
    private Long recordId;

    @Column(name = "object_key", length = 1024, nullable = false)
    private String objectKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private RecordProcessingOutboxStatus status;

    @Column(name = "publish_attempts", nullable = false)
    private int publishAttempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** 상태 변경 시각. stuck PUBLISHING 회수(reaper) 기준으로 사용한다. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private RecordProcessingOutbox(Long recordId, String objectKey) {
        this.recordId = recordId;
        this.objectKey = objectKey;
        this.status = RecordProcessingOutboxStatus.PENDING;
        this.publishAttempts = 0;
    }

    /** 새 후처리 요청을 PENDING 상태로 적재한다. confirm 트랜잭션 안에서 호출된다. */
    public static RecordProcessingOutbox enqueue(Long recordId, String objectKey) {
        return new RecordProcessingOutbox(recordId, objectKey);
    }

    public void markPublishing() {
        this.status = RecordProcessingOutboxStatus.PUBLISHING;
        this.publishAttempts++;
    }

    public void markPublished() {
        this.status = RecordProcessingOutboxStatus.PUBLISHED;
    }

    /** nack/timeout/unroutable 또는 stuck 회수 시 — 다음 sweep 에서 재발행되도록 되돌린다. */
    public void markPending() {
        this.status = RecordProcessingOutboxStatus.PENDING;
    }

    public void markFailed() {
        this.status = RecordProcessingOutboxStatus.FAILED;
    }

    public boolean exceededMaxAttempts() {
        return publishAttempts >= MAX_PUBLISH_ATTEMPTS;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
