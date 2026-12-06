package com.limbing.limbing.record.internal.service;

import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.infra.S3FileStorage;
import com.limbing.limbing.record.internal.scheduler.RecordVideoDeletionScheduler;
import com.limbing.video.core.ProcessedVideo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 영상 후처리 6단계 — 키로 공개 URL 을 확정하고 COMPLETED 로 전이한 뒤, 트랜스코딩했으면 원본 purge 를 예약한다.
 *
 * <p>앱이 직접 처리한 경로({@link RecordVideoPostProcessor}, local 모드)와 워커의 완료 메시지 경로
 * ({@code RecordVideoCompletedListener})가 같은 코드를 쓰도록 여기 모았다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordVideoCompletionService {

    private final S3FileStorage s3FileStorage;
    private final RecordMarkingFacadeService recordMarkingFacadeService;
    private final RecordVideoDeletionScheduler recordVideoDeletionScheduler;

    public void complete(Long recordId, ProcessedVideo processed) {
        String videoUrl = s3FileStorage.toPublicUrl(processed.servingKey());
        String thumbnailUrl = s3FileStorage.toPublicUrl(processed.thumbnailKey());
        recordMarkingFacadeService.markCompleted(recordId, videoUrl, thumbnailUrl);
        if (processed.transcoded()) {
            recordVideoDeletionScheduler.scheduleVideoPurge(recordId, processed.sourceKey(), null);
            log.info("[record {}] 6/6 original scheduled for purge (key={})", recordId, processed.sourceKey());
        }
        log.info("[record {}] 6/6 marked COMPLETED. video={} thumbnail={}", recordId, videoUrl, thumbnailUrl);
    }
}
