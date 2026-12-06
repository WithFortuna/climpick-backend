package com.limbing.limbing.record.internal.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.service.RecordMarkingFacadeService;
import com.limbing.video.core.messaging.RecordVideoProcessConstant;
import com.limbing.video.core.messaging.RecordVideoProcessMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 영상 후처리 최종 실패(DLQ) 소비자.
 *
 * <p>재시도 소진·영구 실패로 dead-letter 된 건을 받아 기록을 FAILED 로 전이하고,
 * 원본 영상/썸네일을 유예 기간 뒤 물리 삭제하도록 예약한다.
 * 유예 기간 안에는 원본이 S3 에 남아 있으므로, outbox 재적재만으로 재업로드 없이 재처리할 수 있다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordVideoDlqListener {

    private final RecordMarkingFacadeService recordMarkingFacadeService;

    // TODO: 실패 리포트 적재/알림 연동
    @RabbitListener(id = RecordVideoListenerConstant.DLQ_LISTENER_ID,
            queues = RecordVideoProcessConstant.DLQ_QUEUE)
    public void onDeadLetter(RecordVideoProcessMessage message) {
        log.error("영상 후처리 최종 실패(DLQ) — recordId={}, objectKey={}", message.recordId(), message.objectKey());
        // 지연 도착한 실패 신호가 이후 상태(재업로드 PENDING 등)를 덮어쓰지 않도록 PROCESSING 일 때만 전이한다.
        recordMarkingFacadeService.markFailedIfProcessing(message.recordId());
    }
}
