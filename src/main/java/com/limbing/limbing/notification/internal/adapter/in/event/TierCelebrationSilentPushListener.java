package com.limbing.limbing.notification.internal.adapter.in.event;

import java.util.Map;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.notification.internal.application.service.DeliverSilentPushService;
import com.limbing.limbing.notification.internal.config.NotificationAsyncConfig;
import com.limbing.limbing.rank.TierCelebrationPendingEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 승급 연출이 pending 이 된 사용자에게 데이터 전용 메시지를 보낸다 (RANK-009). 앱이 떠 있으면 즉시 조회해
 * 연출을 띄우고, 아니면 OS 가 미루거나 버려도 다음 포그라운드 복귀 조회가 맡는다.
 *
 * <p>payload 에 티어를 싣지 않는다 — 앱은 메시지 내용을 읽지 않고 항상 서버 조회로 판단한다. 알림 행을 만들지 않으므로
 * 예외는 발송 서비스가 흡수하고 publication 은 그대로 완료된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class TierCelebrationSilentPushListener {

    static final String DATA_TYPE = "TIER_CELEBRATION_PENDING";

    private final DeliverSilentPushService deliverSilentPushService;

    @Async(NotificationAsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener
    public void handle(TierCelebrationPendingEvent event) {
        log.debug("[notification] tier celebration pending: userId={}, tier={}", event.userId(), event.tier());
        deliverSilentPushService.deliverBestEffort(event.userId(), Map.of(DeliverSilentPushService.TYPE_KEY, DATA_TYPE));
    }
}
