package com.limbing.limbing.record.internal.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.limbing.limbing.record.internal.domain.RecordVideoDeletion;
import com.limbing.limbing.record.internal.domain.VideoDeletionStatus;

public interface RecordVideoDeletionRepository extends JpaRepository<RecordVideoDeletion, Long> {

    @Query("""
            select d from RecordVideoDeletion d
            where d.status = :status and d.purgeAfter <= :threshold
            order by d.purgeAfter asc
            """)
    List<RecordVideoDeletion> findDuePurgeTargets(
            @Param("status") VideoDeletionStatus status,
            @Param("threshold") Instant threshold,
            Pageable pageable);

    List<RecordVideoDeletion> findAllByRecordIdIn(List<Long> recordIds);

    @Modifying
    @Query("delete from RecordVideoDeletion d where d.recordId in :recordIds")
    void deleteAllByRecordIdIn(@Param("recordIds") List<Long> recordIds);
}
