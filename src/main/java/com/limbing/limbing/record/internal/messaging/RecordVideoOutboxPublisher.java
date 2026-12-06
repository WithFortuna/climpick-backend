package com.limbing.limbing.record.internal.messaging;

import java.util.List;

import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.service.RecordProcessingOutboxService;
import com.limbing.limbing.record.internal.service.RecordProcessingOutboxService.ClaimedOutbox;
import com.limbing.video.core.messaging.RecordVideoProcessConstant;
import com.limbing.video.core.messaging.RecordVideoProcessMessage;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * outbox 의 PENDING 건을 주기적으로 RabbitMQ 로 발행하는 sweeper.
 *
 * <p>발행 보장: <b>persistent 메시지</b>로 보내고, <b>publisher confirm</b> 으로 결과를 받아
 * ack(라우팅 성공) → PUBLISHED, nack/timeout/unroutable → PENDING(다음 주기 재발행)으로 마킹한다.
 * confirm 콜백은 broker IO 스레드에서 호출되므로 상태 변경은 트랜잭션 빈
 * {@link RecordProcessingOutboxService} 에 위임한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordVideoOutboxPublisher {

    private static final int SWEEP_BATCH_SIZE = 100;

    private final RabbitTemplate recordVideoRabbitTemplate;
    private final RecordProcessingOutboxService outboxService;

    @PostConstruct
    void registerCallbacks() {
        recordVideoRabbitTemplate.setConfirmCallback(this::onConfirm);
        recordVideoRabbitTemplate.setReturnsCallback(returned -> log.error(
                "영상 후처리 메시지 라우팅 실패(unroutable) — replyText={}, exchange={}, routingKey={}",
                returned.getReplyText(), returned.getExchange(), returned.getRoutingKey()));
    }

    // @SchedulerLock 을 붙이지 않는다 — SKIP LOCKED 클레임이라 다중 인스턴스 안전하고,
    // 락 없는 중복 sweep 이 지연·가용성(한 인스턴스가 죽어도 즉시 이어받음)에 유리하다.
    @Scheduled(fixedDelayString = "${record.video-outbox.sweep-interval-ms:5000}")
    public void sweep() {
        List<ClaimedOutbox> claimed = outboxService.claimForPublish(SWEEP_BATCH_SIZE);
        for (ClaimedOutbox item : claimed) {
            publish(item);
        }
    }

    private void publish(ClaimedOutbox item) {
        CorrelationData correlationData = new CorrelationData(String.valueOf(item.id()));
        recordVideoRabbitTemplate.convertAndSend(
                RecordVideoProcessConstant.PROCESS_EXCHANGE,
                RecordVideoProcessConstant.PROCESS_ROUTING_KEY,
                new RecordVideoProcessMessage(item.recordId(), item.objectKey()),
                message -> {
                    message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                    return message;
                },
                correlationData
        );
    }

    private void onConfirm(CorrelationData correlationData, boolean ack, String cause) {
        if (correlationData == null || correlationData.getId() == null) {
            return;
        }
        Long outboxId = Long.valueOf(correlationData.getId());
        // mandatory 발행에서 unroutable 이면 Basic.Return 후에도 ack 가 오므로 returned 여부를 함께 본다.
        if (ack && correlationData.getReturned() == null) {
            outboxService.markPublished(outboxId);
            return;
        }
        log.warn("영상 후처리 메시지 발행 미확정 — outboxId={}, ack={}, cause={}, returned={}",
                outboxId, ack, cause, correlationData.getReturned() != null);
        outboxService.markPending(outboxId);
    }
}
