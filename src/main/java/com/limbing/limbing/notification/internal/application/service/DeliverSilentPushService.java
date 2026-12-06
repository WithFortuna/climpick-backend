package com.limbing.limbing.notification.internal.application.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.limbing.limbing.notification.internal.application.port.out.LoadUserDevicePort;
import com.limbing.limbing.notification.internal.application.port.out.PushSendResult;
import com.limbing.limbing.notification.internal.application.port.out.SendSilentPushPort;
import com.limbing.limbing.notification.internal.application.port.out.UpdateUserDevicePort;
import com.limbing.limbing.notification.internal.config.NotificationPushProperties;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 앱을 깨우기만 하는 데이터 전용 메시지의 best-effort 발송. 알림 설정(pushEnabled·achievementEnabled)·성취
 * 푸시 상한·{@code notifications} 테이블을 모두 타지 않는다 — 화면에 아무것도 띄우지 않고, 근거는 서버 조회 결과이기
 * 때문이다. 같은 계정의 모든 활성 기기에 보낸다.
 *
 * <p>트랜잭션을 열지 않고 예외를 밖으로 내보내지 않는 이유는 {@link DeliverPushService} 와 같다. 재전송도 없다 —
 * 백그라운드 전달은 OS 가 미루거나 버릴 수 있고, 그 경우는 앱의 포그라운드 복귀 조회가 맡는다.
 *
 * <p>노출 메트릭: {@code notification_silent_push_failed_total{type=...}} — 예외로 끝난 발송 시도 수.
 */
@Slf4j
@Service
public class DeliverSilentPushService {

    public static final String TYPE_KEY = "type";

    private final LoadUserDevicePort loadUserDevicePort;
    private final SendSilentPushPort sendSilentPushPort;
    private final UpdateUserDevicePort updateUserDevicePort;
    private final NotificationPushProperties pushProperties;
    private final MeterRegistry meterRegistry;

    public DeliverSilentPushService(LoadUserDevicePort loadUserDevicePort,
                                    SendSilentPushPort sendSilentPushPort,
                                    UpdateUserDevicePort updateUserDevicePort,
                                    NotificationPushProperties pushProperties,
                                    MeterRegistry meterRegistry) {
        this.loadUserDevicePort = loadUserDevicePort;
        this.sendSilentPushPort = sendSilentPushPort;
        this.updateUserDevicePort = updateUserDevicePort;
        this.pushProperties = pushProperties;
        this.meterRegistry = meterRegistry;
    }

    /** {@code data} 는 {@code type} 을 포함해야 한다 — 앱이 그 값으로 무슨 조회를 할지 정한다. */
    public void deliverBestEffort(Long userId, Map<String, String> data) {
        String type = data.get(TYPE_KEY);
        if (!pushProperties.dataMessageEnabled()) {
            log.debug("[notification] silent push disabled, skipping: userId={}, type={}", userId, type);
            return;
        }
        try {
            List<String> tokens = loadUserDevicePort.findActiveTokens(userId);
            if (tokens.isEmpty()) {
                return;
            }
            PushSendResult result = sendSilentPushPort.sendData(tokens, data);
            result.invalidTokens().forEach(updateUserDevicePort::deactivate);
        } catch (RuntimeException e) {
            Counter.builder("notification.silent_push.failed")
                    .tag(TYPE_KEY, String.valueOf(type))
                    .description("예외로 끝난 best-effort 데이터 전용 메시지 발송 시도 수")
                    .register(meterRegistry)
                    .increment();
            log.warn("[notification] silent push delivery failed (best-effort): userId={}, type={}", userId, type, e);
        }
    }
}
