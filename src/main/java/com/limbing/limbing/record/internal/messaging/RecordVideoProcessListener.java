package com.limbing.limbing.record.internal.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.service.RecordVideoPostProcessor;
import com.limbing.video.core.messaging.RecordVideoProcessConstant;
import com.limbing.video.core.messaging.RecordVideoProcessMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 영상 후처리 작업 큐 소비자.
 *
 * <p>at-least-once 전달을 전제로, 처리 시작 전에 기록이 여전히 PROCESSING 인지 확인해
 * 재전달·지연 도착 메시지를 멱등하게 스킵한다. 처리 실패는 예외로 전파되어
 * 리스너 컨테이너의 재시도 정책(일시 장애 재시도 → 소진/영구 실패 시 DLQ)을 태운다.
 *
 * <p>{@code record.video.processing.mode=local}(기본)일 때만 등록된다. {@code remote} 면 Oracle 워커만 이 큐를 소비하고,
 * 앱은 완료 메시지({@code RecordVideoCompletedListener})로 결과만 반영한다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = RecordVideoListenerConstant.PROCESSING_MODE_PROPERTY, havingValue = "local",
        matchIfMissing = true)
@RequiredArgsConstructor
public class RecordVideoProcessListener {

    private final RecordRepository recordRepository;
    private final RecordVideoPostProcessor recordVideoPostProcessor;

    @RabbitListener(
            id = RecordVideoListenerConstant.PROCESS_LISTENER_ID,
            queues = RecordVideoProcessConstant.PROCESS_QUEUE,
            containerFactory = RecordVideoListenerConstant.LISTENER_FACTORY
    )
    public void onMessage(RecordVideoProcessMessage message) {
        Record record = recordRepository.findById(message.recordId()).orElse(null);
        if (record == null) {
            log.warn("영상 후처리 메시지 스킵 — 존재하지 않는 기록. recordId={}", message.recordId());
            return;
        }
        if (record.getStatus() != RecordStatus.PROCESSING) {
            log.info("영상 후처리 메시지 스킵 — PROCESSING 이 아님(재전달/지연 도착). recordId={}, status={}",
                    message.recordId(), record.getStatus());
            return;
        }
        recordVideoPostProcessor.processUploadedVideo(message.recordId(), message.objectKey());
    }
}
