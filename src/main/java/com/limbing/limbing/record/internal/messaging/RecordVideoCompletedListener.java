package com.limbing.limbing.record.internal.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.service.RecordVideoCompletionService;
import com.limbing.video.core.ProcessedVideo;
import com.limbing.video.core.messaging.RecordVideoProcessCompletedMessage;
import com.limbing.video.core.messaging.RecordVideoProcessConstant;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 워커의 영상 후처리 완료 메시지 소비자 — 6단계(URL 확정·COMPLETED·원본 purge 예약)를 앱에서 반영한다.
 *
 * <p>처리 모드와 상관없이 항상 켠다. 그래야 앱(local)과 워커가 처리 큐를 나눠 받는 카나리 동안에도 워커 처리분이 반영된다.
 *
 * <p>at-least-once 라 같은 완료가 다시 오거나, 앱이 이미 다른 경로로 끝낸 뒤 늦게 올 수 있다. 기록이 PROCESSING 일 때만
 * 반영하고 나머지는 스킵한다. 반영 실패는 예외로 올려 재시도(DB 일시 장애)하고, 소진·영구 실패는 완료 DLQ 로 간다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordVideoCompletedListener {

    private final RecordRepository recordRepository;
    private final RecordVideoCompletionService completionService;

    @RabbitListener(
            id = RecordVideoListenerConstant.COMPLETED_LISTENER_ID,
            queues = RecordVideoProcessConstant.COMPLETED_QUEUE,
            containerFactory = RecordVideoListenerConstant.LISTENER_FACTORY
    )
    public void onMessage(RecordVideoProcessCompletedMessage message) {
        Record record = recordRepository.findById(message.recordId()).orElse(null);
        if (record == null) {
            log.warn("영상 완료 메시지 스킵 — 존재하지 않는 기록. recordId={}", message.recordId());
            return;
        }
        if (record.getStatus() != RecordStatus.PROCESSING) {
            log.info("영상 완료 메시지 스킵 — PROCESSING 이 아님(중복/지연 도착). recordId={}, status={}",
                    message.recordId(), record.getStatus());
            return;
        }
        log.info("[record {}] ◀ 워커 처리 완료 수신 (transcoded={})", message.recordId(), message.transcoded());
        completionService.complete(message.recordId(), new ProcessedVideo(
                message.sourceKey(), message.servingKey(), message.thumbnailKey(), message.transcoded()));
    }
}
