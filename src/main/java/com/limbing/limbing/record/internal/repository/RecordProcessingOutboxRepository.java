package com.limbing.limbing.record.internal.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.limbing.limbing.record.internal.domain.RecordProcessingOutbox;

public interface RecordProcessingOutboxRepository extends JpaRepository<RecordProcessingOutbox, Long> {

    /**
     * 여러 publisher 인스턴스가 동시에 같은 행을 집지 않도록 FOR UPDATE SKIP LOCKED 로 잠긴 행을 건너뛴다.
     */
    @Query(value = """
            select * from record_processing_outbox
            where status = :status
            limit :limitSize
            for update skip locked
            """, nativeQuery = true)
    List<RecordProcessingOutbox> claimByStatusSkipLocked(
            @Param("status") String status,
            @Param("limitSize") int limitSize);

    /** confirm 이 끝내 도착하지 않아 PUBLISHING 에 묶인 채 방치된 행 회수용. */
    @Query(value = """
            select * from record_processing_outbox
            where status = :status and updated_at <= :threshold
            limit :limitSize
            for update skip locked
            """, nativeQuery = true)
    List<RecordProcessingOutbox> claimStuckByStatusSkipLocked(
            @Param("status") String status,
            @Param("threshold") Instant threshold,
            @Param("limitSize") int limitSize);
}
