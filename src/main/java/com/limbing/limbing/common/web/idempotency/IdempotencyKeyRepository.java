package com.limbing.limbing.common.web.idempotency;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, Long> {

    Optional<IdempotencyKey> findByUserIdAndKey(Long userId, String key);

    /**
     * 점유가 만료된 IN_PROGRESS 행만 넘겨받는다. 조건부 UPDATE 라 둘이 동시에 넘겨받으려 해도 한쪽만 1건이다.
     */
    @Modifying
    @Query("""
            update IdempotencyKey k set k.leaseUntil = :leaseUntil
            where k.id = :id and k.status = com.limbing.limbing.common.web.idempotency.IdempotencyKey.Status.IN_PROGRESS
              and k.leaseUntil <= :now
            """)
    int takeOverExpiredLease(@Param("id") Long id, @Param("now") Instant now, @Param("leaseUntil") Instant leaseUntil);

    @Modifying
    @Query("""
            update IdempotencyKey k
            set k.status = com.limbing.limbing.common.web.idempotency.IdempotencyKey.Status.COMPLETED,
                k.responseStatus = :status, k.responseContentType = :contentType, k.responseBody = :body
            where k.id = :id
            """)
    int complete(@Param("id") Long id, @Param("status") int status, @Param("contentType") String contentType,
            @Param("body") String body);

    @Modifying
    @Query("""
            update IdempotencyKey k
            set k.status = com.limbing.limbing.common.web.idempotency.IdempotencyKey.Status.COMPLETED,
                k.responseStatus = :status, k.responseContentType = null, k.responseBody = null,
                k.responseBodyOmitted = true
            where k.id = :id
            """)
    int completeWithoutBody(@Param("id") Long id, @Param("status") int status);

    @Modifying
    @Query("delete from IdempotencyKey k where k.id = :id")
    int release(@Param("id") Long id);

    /** 보관 기간이 지난 행을 지운다. LIMIT 은 JPQL 에 없어 네이티브로 쓴다. */
    @Modifying
    @Query(value = "DELETE FROM idempotency_keys WHERE created_at < :cutoff LIMIT :batchSize", nativeQuery = true)
    int purgeCreatedBefore(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}
