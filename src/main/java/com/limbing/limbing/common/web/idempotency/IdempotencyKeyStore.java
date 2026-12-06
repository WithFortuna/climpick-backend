package com.limbing.limbing.common.web.idempotency;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 멱등키 행의 쓰기. 메서드마다 독립 트랜잭션(REQUIRES_NEW)으로 즉시 커밋한다.
 *
 * <p>선점이 업무 트랜잭션과 묶이면 커밋 전까지 다른 인스턴스가 "처리 중"을 볼 수 없어 동시 재전송을 못 막는다.
 * 완료 기록도 업무 커밋 뒤에 따로 쓰므로, 업무가 롤백되면 완료 기록이 남지 않고 재전송이 다시 실행된다.
 */
@Component
@RequiredArgsConstructor
class IdempotencyKeyStore {

    private final IdempotencyKeyRepository repository;

    /** 유니크 위반(이미 선점됨)은 {@link org.springframework.dao.DataIntegrityViolationException} 으로 올라간다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long insert(Long userId, String key, String fingerprint, Instant leaseUntil) {
        return repository.saveAndFlush(IdempotencyKey.reserve(userId, key, fingerprint, leaseUntil)).getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<IdempotencyKey> find(Long userId, String key) {
        return repository.findByUserIdAndKey(userId, key);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean takeOverExpiredLease(Long id, Instant now, Instant leaseUntil) {
        return repository.takeOverExpiredLease(id, now, leaseUntil) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(Long id, int status, String contentType, String body) {
        repository.complete(id, status, contentType, body);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeWithoutBody(Long id, int status) {
        repository.completeWithoutBody(id, status);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(Long id) {
        repository.release(id);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int purgeCreatedBefore(Instant cutoff, int batchSize) {
        return repository.purgeCreatedBefore(cutoff, batchSize);
    }
}
