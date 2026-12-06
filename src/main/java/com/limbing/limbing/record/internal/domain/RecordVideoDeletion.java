package com.limbing.limbing.record.internal.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [INTERNAL] 삭제 대상 영상 리소스. {@code record_video_deletions} 테이블에 매핑된다.
 *
 * 배치가 {@code purgeAfter}(교체 시점 + 유예기간) 를 지난 {@link VideoDeletionStatus#PENDING} 행을 골라 수행한다.
 */
@Entity
@Table(name = "record_video_deletions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecordVideoDeletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "record_id", nullable = false)
    private Long recordId;

    @Column(name = "video_object_key", length = 2083, nullable = false)
    private String videoObjectKey;

    @Column(name = "thumbnail_object_key", length = 2083)
    private String thumbnailObjectKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private VideoDeletionStatus status;

    @Column(name = "purge_after", nullable = false)
    private Instant purgeAfter;

    @Column(name = "purged_at")
    private Instant purgedAt;

    private RecordVideoDeletion(Long recordId, String videoObjectKey, String thumbnailObjectKey, Instant purgeAfter) {
        this.recordId = recordId;
        this.videoObjectKey = videoObjectKey;
        this.thumbnailObjectKey = thumbnailObjectKey;
        this.status = VideoDeletionStatus.PENDING;
        this.purgeAfter = purgeAfter;
        this.purgedAt = null;
    }

    /**
     * 삭제 대상 영상 리소스를 예약한다. {@code purgeAfter} 이후 배치가 물리 삭제하도록 PENDING 으로 생성한다.
     */
    public static RecordVideoDeletion schedule(Long recordId, String videoObjectKey,
            String thumbnailObjectKey, Instant purgeAfter) {
        return new RecordVideoDeletion(recordId, videoObjectKey, thumbnailObjectKey, purgeAfter);
    }

    /** 배치가 스토리지 물리 삭제를 마쳤을 때 호출. PURGED 로 전이하고 삭제 시각을 남긴다. */
    public void markPurged(Instant purgedAt) {
        this.status = VideoDeletionStatus.PURGED;
        this.purgedAt = purgedAt;
    }
}
