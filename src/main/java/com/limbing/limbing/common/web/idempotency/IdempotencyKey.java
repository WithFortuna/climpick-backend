package com.limbing.limbing.common.web.idempotency;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [INTERNAL] 쓰기 요청 한 건의 멱등 처리 상태. "같은 요청이 다시 왔다"만 판정한다 —
 * 다른 요청끼리의 충돌(두 기기가 같은 자원을 고침)은 자원 쪽 버전 검사가 맡는다.
 *
 * <p>선점은 {@code (user_id, idempotency_key)} 유니크 제약이 한다. 애플리케이션 선조회는 커밋 전
 * 동시 재전송에 뚫리므로 INSERT 의 유니크 위반이 곧 "이미 처리 중" 판정이다.
 */
@Entity
@Table(
        name = "idempotency_keys",
        uniqueConstraints = @UniqueConstraint(
                name = IdempotencyKey.UNIQUE_KEY,
                columnNames = {"user_id", "idempotency_key"}
        ),
        indexes = @Index(name = "idx_idempotency_keys_created_at", columnList = "created_at")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IdempotencyKey {

    public static final String UNIQUE_KEY = "uq_idempotency_keys_user_key";
    public static final int KEY_COLUMN_LENGTH = 64;

    public enum Status { IN_PROGRESS, COMPLETED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "idempotency_key_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "idempotency_key", length = KEY_COLUMN_LENGTH, nullable = false)
    private String key;

    /** 메서드·경로·쿼리·본문의 SHA-256. 같은 키에 다른 지문이 오면 키 재사용(422)이다. */
    @Column(name = "request_fingerprint", length = 64, nullable = false)
    private String requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private Status status;

    /** IN_PROGRESS 점유 만료 시각. 지나면 처리 중 죽은 요청으로 보고 다음 재전송이 넘겨받는다. */
    @Column(name = "lease_until", nullable = false)
    private Instant leaseUntil;

    @Column(name = "response_status")
    private Integer responseStatus;

    @Column(name = "response_content_type", length = 100)
    private String responseContentType;

    @Column(name = "response_body", columnDefinition = "MEDIUMTEXT")
    private String responseBody;

    /** 응답이 저장 상한을 넘어 상태 코드만 남겼다. 재전송에는 본문 대신 "다시 조회하라"는 봉투가 간다. */
    @Column(name = "response_body_omitted", nullable = false)
    private boolean responseBodyOmitted;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    private IdempotencyKey(Long userId, String key, String requestFingerprint, Instant leaseUntil) {
        this.userId = userId;
        this.key = key;
        this.requestFingerprint = requestFingerprint;
        this.status = Status.IN_PROGRESS;
        this.leaseUntil = leaseUntil;
    }

    static IdempotencyKey reserve(Long userId, String key, String requestFingerprint, Instant leaseUntil) {
        return new IdempotencyKey(userId, key, requestFingerprint, leaseUntil);
    }

    boolean isCompleted() {
        return status == Status.COMPLETED;
    }

    boolean isLeaseExpired(Instant now) {
        return !now.isBefore(leaseUntil);
    }

    boolean matches(String fingerprint) {
        return requestFingerprint.equals(fingerprint);
    }
}
