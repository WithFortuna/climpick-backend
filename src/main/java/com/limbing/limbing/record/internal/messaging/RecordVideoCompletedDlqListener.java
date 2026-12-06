package com.limbing.limbing.record.internal.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.limbing.video.core.messaging.RecordVideoProcessCompletedMessage;
import com.limbing.video.core.messaging.RecordVideoProcessConstant;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 완료 반영 최종 실패(완료 DLQ) 소비자. 로그·메트릭만 남긴다 — 재처리는 수동이다.
 *
 * <p>이 건은 워커가 산출물을 이미 올렸고 기록은 PROCESSING 에 남는다. 원인(DB 장애 등)을 고친 뒤
 * 관리 UI 에서 완료 DLQ 메시지를 완료 큐로 다시 옮기면 반영된다(Shovel/Move messages).
 *
 * <p>메트릭: {@code record.video.completed.dlq}(카운터).
 */
@Slf4j
@Component
public class RecordVideoCompletedDlqListener {

    private final Counter deadLettered;

    public RecordVideoCompletedDlqListener(MeterRegistry meterRegistry) {
        this.deadLettered = Counter.builder("record.video.completed.dlq")
                .description("완료 반영에 끝내 실패해 완료 DLQ 로 간 영상 완료 메시지 수")
                .register(meterRegistry);
    }

    @RabbitListener(id = RecordVideoListenerConstant.COMPLETED_DLQ_LISTENER_ID,
            queues = RecordVideoProcessConstant.COMPLETED_DLQ_QUEUE)
    public void onDeadLetter(RecordVideoProcessCompletedMessage message) {
        deadLettered.increment();
        log.error("영상 완료 반영 최종 실패(완료 DLQ) — 수동 재처리 필요. recordId={}, servingKey={}, thumbnailKey={}, transcoded={}",
                message.recordId(), message.servingKey(), message.thumbnailKey(), message.transcoded());
    }
}
