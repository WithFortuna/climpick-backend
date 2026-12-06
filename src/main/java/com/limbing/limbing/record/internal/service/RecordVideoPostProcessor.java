package com.limbing.limbing.record.internal.service;

import org.springframework.stereotype.Component;

import com.limbing.video.core.ProcessedVideo;
import com.limbing.video.core.VideoPostProcessingPipeline;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] RECORD-001 영상 후처리 오케스트레이터(local 모드 — 앱이 직접 처리).
 *
 * <p>1~5단계는 {@link VideoPostProcessingPipeline}(:video-core, 워커와 공유), 6단계는 {@link RecordVideoCompletionService}.
 * local 은 DB 가 같은 프로세스에 있으니 완료 메시지를 거치지 않고 바로 반영한다.
 *
 * <p>RabbitMQ 리스너({@code RecordVideoProcessListener})가 호출한다. 실패는 예외로 전파해
 * 리스너 컨테이너의 재시도 정책(일시 장애 재시도 → 소진/영구 실패 시 DLQ → FAILED 마킹)에 맡긴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordVideoPostProcessor {

    private final VideoPostProcessingPipeline pipeline;
    private final RecordVideoCompletionService completionService;

    /**
     * 후처리 진입점. 실패 시 예외가 호출자(RabbitMQ 리스너)로 전파된다.
     *
     * @param recordId        대상 기록 ID
     * @param sourceObjectKey 1차에서 저장해 둔 원본 영상의 S3 객체 키
     */
    public void processUploadedVideo(Long recordId, String sourceObjectKey) {
        long startedAt = System.currentTimeMillis();
        log.info("[record {}] ▶ START processing (key={})", recordId, sourceObjectKey);
        try {
            ProcessedVideo processed = pipeline.process(recordId, sourceObjectKey);
            completionService.complete(recordId, processed);
            log.info("[record {}] ✔ DONE in {}ms", recordId, System.currentTimeMillis() - startedAt);
        } catch (RuntimeException e) {
            log.error("[record {}] x FAILED (key={}): {}", recordId, sourceObjectKey, e.getMessage(), e);
            throw e;
        }
    }
}
