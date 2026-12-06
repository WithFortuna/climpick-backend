package com.limbing.limbing.record.internal.scheduler;

import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.limbing.limbing.record.internal.domain.RecordVideoDeletion;
import com.limbing.video.core.storage.RecordVideoArtifactKeys;
import com.limbing.limbing.record.internal.infra.S3FileStorage;
import com.limbing.limbing.record.internal.repository.RecordVideoDeletionRepository;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 기록의 영상/썸네일 리소스를 삭제 대상으로 등록하는 공용 컴포넌트.
 */
@Component
@RequiredArgsConstructor
public class RecordVideoDeletionScheduler {

    /** 소프트 삭제된 영상을 스토리지에서 물리 삭제하기까지의 유예 기간. */
    private static final Duration PURGE_GRACE_PERIOD = Duration.ofDays(30);

    private final RecordVideoDeletionRepository recordVideoDeletionRepository;
    private final S3FileStorage s3FileStorage;
    private final RecordVideoArtifactKeys recordVideoArtifactKeys;

    /**
     * 기록이 가리키던 영상/썸네일 리소스를 삭제 대상 테이블에 등록한다. 아직 영상이 없는 기록이면 건너뛴다.
     * 물리 삭제 시점은 등록 시점으로부터 {@link #PURGE_GRACE_PERIOD} 뒤로 정한다.
     */
    public void scheduleVideoPurge(Long recordId, String videoUrlOrKey, String thumbnailUrlOrKey) {
        String videoKey = s3FileStorage.toObjectKey(videoUrlOrKey);
        if (!StringUtils.hasText(videoKey)) {
            return;
        }
        String thumbnailKey = s3FileStorage.toObjectKey(thumbnailUrlOrKey);
        recordVideoDeletionRepository.save(RecordVideoDeletion.schedule(
                recordId, videoKey, thumbnailKey, Instant.now().plus(PURGE_GRACE_PERIOD)));
    }

    /**
     * 최종 실패한 기록의 원본과, 실패 전 업로드됐을 수 있는 파생 산출물(썸네일·트랜스코딩본)을 함께 예약한다.
     * 산출물은 실제 업로드 여부를 알 수 없지만 S3 삭제가 멱등이므로 파생 키를 그대로 예약해도 안전하다.
     */
    public void scheduleFailedVideoPurge(Long recordId, String sourceUrlOrKey) {
        String sourceKey = s3FileStorage.toObjectKey(sourceUrlOrKey);
        if (!StringUtils.hasText(sourceKey)) {
            return;
        }
        scheduleVideoPurge(recordId, sourceKey, recordVideoArtifactKeys.thumbnailKeyOf(sourceKey));
        scheduleVideoPurge(recordId, recordVideoArtifactKeys.transcodedKeyOf(sourceKey), null);
    }
}
