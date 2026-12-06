package com.limbing.limbing.common.web.idempotency;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.limbing.limbing.common.exception.mysql.MySQLConstraintViolations;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Acquired;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.InProgress;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Mismatch;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Replay;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.ReplayWithoutBody;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 멱등키 선점 규칙. 트랜잭션을 열지 않고 {@link IdempotencyKeyStore} 의 독립 트랜잭션을 순서대로 부른다.
 *
 * <p>INSERT 를 먼저 시도하고 유니크 위반일 때만 기존 행을 읽는다. 선조회 뒤 INSERT 는 커밋 전 동시 재전송에서
 * 둘 다 "없음"을 보고 둘 다 실행되므로 순서를 거꾸로 두지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class IdempotencyReservationService {

    /** INSERT 실패 → 조회 사이에 소유자가 행을 풀어(5xx 로 release) 비어 보이는 경우에 대비한 재시도 횟수. */
    private static final int MAX_ATTEMPTS = 2;

    private final IdempotencyKeyStore store;
    private final IdempotencyProperties properties;

    IdempotencyReservation reserve(Long userId, String key, String fingerprint, Instant now) {
        Instant leaseUntil = now.plus(properties.lease());
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                return new Acquired(store.insert(userId, key, fingerprint, leaseUntil));
            } catch (DataIntegrityViolationException e) {
                if (!MySQLConstraintViolations.isDuplicateErrorFor(e.getMostSpecificCause(), IdempotencyKey.UNIQUE_KEY)) {
                    throw e;
                }
            }
            Optional<IdempotencyKey> existing = store.find(userId, key);
            if (existing.isPresent()) {
                return resolveExisting(existing.get(), fingerprint, now, leaseUntil);
            }
        }
        return new InProgress();
    }

    private IdempotencyReservation resolveExisting(IdempotencyKey existing, String fingerprint, Instant now,
            Instant leaseUntil) {
        if (!existing.matches(fingerprint)) {
            return new Mismatch();
        }
        if (existing.isCompleted()) {
            return existing.isResponseBodyOmitted()
                    ? new ReplayWithoutBody(existing.getResponseStatus())
                    : new Replay(existing.getResponseStatus(), existing.getResponseContentType(),
                            existing.getResponseBody());
        }
        if (existing.isLeaseExpired(now) && store.takeOverExpiredLease(existing.getId(), now, leaseUntil)) {
            log.warn("[idempotency] taking over expired lease: id={}, userId={}", existing.getId(),
                    existing.getUserId());
            return new Acquired(existing.getId());
        }
        return new InProgress();
    }

    /**
     * 업무는 이미 커밋됐으므로 키를 풀지 않는다 — 풀면 재전송이 업무를 다시 실행한다. 응답이 상한을 넘으면 상태 코드만
     * 남긴다. 기록 실패는 재시도하지 않고 로그만 남긴다. 행은 IN_PROGRESS 로 남아 점유 만료 뒤 재실행될 수 있으므로
     * 이중 효과는 각 API 의 자연 키 유니크 제약이 막는다.
     */
    void complete(Long id, int status, String contentType, byte[] body) {
        try {
            if (body.length > properties.responseMaxBytes()) {
                log.warn("[idempotency] response too large to store ({} bytes), keeping status only for key id={}",
                        body.length, id);
                store.completeWithoutBody(id, status);
                return;
            }
            store.complete(id, status, contentType, new String(body, StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            log.warn("[idempotency] failed to record completion for key id={}", id, e);
        }
    }

    void release(Long id) {
        try {
            store.release(id);
        } catch (RuntimeException e) {
            log.warn("[idempotency] failed to release key id={}", id, e);
        }
    }
}
