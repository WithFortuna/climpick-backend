package com.limbing.limbing.notification.internal.application.service;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.notification.internal.application.port.out.LoadUserDevicePort;
import com.limbing.limbing.notification.internal.application.port.out.PushSendResult;
import com.limbing.limbing.notification.internal.application.port.out.SendSilentPushPort;
import com.limbing.limbing.notification.internal.application.port.out.UpdateUserDevicePort;
import com.limbing.limbing.notification.internal.config.NotificationPushProperties;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
@DisplayName("DeliverSilentPushService 단위 테스트")
class DeliverSilentPushServiceTest {

    private static final long USER_ID = 7L;
    private static final Map<String, String> DATA = Map.of("type", "TIER_CELEBRATION_PENDING");

    @Mock
    private LoadUserDevicePort loadUserDevicePort;
    @Mock
    private SendSilentPushPort sendSilentPushPort;
    @Mock
    private UpdateUserDevicePort updateUserDevicePort;

    @Test
    @DisplayName("데이터 메시지 스위치를 끄면 토큰 조회도 발송도 하지 않는다")
    void shouldNotSend_whenDataMessageDisabled() {
        // given
        DeliverSilentPushService service = service(false);

        // when
        service.deliverBestEffort(USER_ID, DATA);

        // then
        then(loadUserDevicePort).should(never()).findActiveTokens(USER_ID);
        then(sendSilentPushPort).should(never()).sendData(anyList(), anyMap());
    }

    @Test
    @DisplayName("활성 토큰 전부에 보내고 무효로 돌아온 토큰은 비활성화한다")
    void shouldSendToActiveTokensAndDeactivateInvalid_whenEnabled() {
        // given
        DeliverSilentPushService service = service(true);
        given(loadUserDevicePort.findActiveTokens(USER_ID)).willReturn(List.of("a", "b"));
        given(sendSilentPushPort.sendData(List.of("a", "b"), DATA)).willReturn(new PushSendResult(List.of("b")));

        // when
        service.deliverBestEffort(USER_ID, DATA);

        // then
        then(updateUserDevicePort).should().deactivate("b");
        then(updateUserDevicePort).should(never()).deactivate("a");
    }

    @Test
    @DisplayName("발송 예외는 흡수한다 — 신호는 best-effort 이고 publication 을 미완료로 남기지 않는다")
    void shouldSwallowException_whenSendFails() {
        // given
        DeliverSilentPushService service = service(true);
        given(loadUserDevicePort.findActiveTokens(USER_ID)).willReturn(List.of("a"));
        willThrow(new IllegalStateException("fcm down")).given(sendSilentPushPort).sendData(anyList(), anyMap());

        // when / then — 예외가 밖으로 나오지 않는다
        service.deliverBestEffort(USER_ID, DATA);
        then(updateUserDevicePort).shouldHaveNoInteractions();
    }

    private DeliverSilentPushService service(boolean dataMessageEnabled) {
        return new DeliverSilentPushService(loadUserDevicePort, sendSilentPushPort, updateUserDevicePort,
                new NotificationPushProperties(false, dataMessageEnabled, new NotificationPushProperties.Fcm("")),
                new SimpleMeterRegistry());
    }
}
