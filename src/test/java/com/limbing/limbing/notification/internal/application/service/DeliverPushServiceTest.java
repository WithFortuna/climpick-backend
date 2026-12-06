package com.limbing.limbing.notification.internal.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.notification.internal.application.dto.PushMessage;
import com.limbing.limbing.notification.internal.application.exception.PushSendException;
import com.limbing.limbing.notification.internal.application.port.out.AchievementPushCounterPort;
import com.limbing.limbing.notification.internal.application.port.out.LoadNotificationSettingsPort;
import com.limbing.limbing.notification.internal.application.port.out.LoadUserDevicePort;
import com.limbing.limbing.notification.internal.application.port.out.PushSendResult;
import com.limbing.limbing.notification.internal.application.port.out.SendPushPort;
import com.limbing.limbing.notification.internal.application.port.out.UpdateUserDevicePort;
import com.limbing.limbing.notification.internal.config.AchievementPushThrottleProperties;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationSettings;
import com.limbing.limbing.notification.internal.domain.NotificationType;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
@DisplayName("DeliverPushService 단위 테스트")
class DeliverPushServiceTest {

    private static final Long RECIPIENT_ID = 1L;
    private static final Long ACTOR_ID = 2L;
    private static final Duration THROTTLE_WINDOW = Duration.ofMinutes(5);

    @Mock
    private LoadNotificationSettingsPort loadNotificationSettingsPort;
    @Mock
    private LoadUserDevicePort loadUserDevicePort;
    @Mock
    private NotificationMessageRenderer notificationMessageRenderer;
    @Mock
    private SendPushPort sendPushPort;
    @Mock
    private UpdateUserDevicePort updateUserDevicePort;
    @Mock
    private AchievementPushCounterPort achievementPushCounterPort;

    private SimpleMeterRegistry meterRegistry;
    private DeliverPushService deliverPushService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        deliverPushService = new DeliverPushService(loadNotificationSettingsPort, loadUserDevicePort,
                notificationMessageRenderer, sendPushPort, updateUserDevicePort, achievementPushCounterPort,
                new AchievementPushThrottleProperties(THROTTLE_WINDOW, 3), meterRegistry);
    }

    @Test
    @DisplayName("수신자가 푸시를 꺼 두었으면 토큰을 조회하지 않고 끝난다")
    void shouldStop_whenPushDisabledInSettings() {
        // given
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID))
                .willReturn(Optional.of(NotificationSettings.of(RECIPIENT_ID, false, true, true, true, true, true, true)));

        // when
        deliverPushService.deliverBestEffort(likeNotification());

        // then
        then(loadUserDevicePort).shouldHaveNoInteractions();
        then(sendPushPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("설정 행이 없으면 기본값(푸시 ON)으로 보고 진행하되, 활성 디바이스가 없으면 렌더링·발송 없이 끝난다")
    void shouldStop_whenNoActiveDevices() {
        // given
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of());

        // when
        deliverPushService.deliverBestEffort(likeNotification());

        // then
        then(notificationMessageRenderer).shouldHaveNoInteractions();
        then(sendPushPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("렌더링한 메시지를 활성 토큰 전부로 보내고, 무효로 판정된 토큰만 비활성화한다")
    void shouldSendAndDeactivateInvalidTokens_whenDelivering() {
        // given
        Notification notification = likeNotification();
        PushMessage message = new PushMessage("새 좋아요", "판다님이 회원님의 영상을 좋아합니다.",
                Map.of("type", "RECORD_LIKED", "recordId", "10"));
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok", "tok-dead"));
        given(notificationMessageRenderer.render(notification, 1)).willReturn(message);
        given(sendPushPort.send(List.of("tok-ok", "tok-dead"), message.title(), message.body(), message.data()))
                .willReturn(new PushSendResult(List.of("tok-dead")));

        // when
        deliverPushService.deliverBestEffort(notification);

        // then
        then(updateUserDevicePort).should().deactivate("tok-dead");
        then(updateUserDevicePort).should(never()).deactivate("tok-ok");
    }

    @Test
    @DisplayName("정상 발송이면 푸시 실패 카운터는 0 이다")
    void shouldNotIncrementFailedCounter_whenDeliverySucceeds() {
        // given
        Notification notification = likeNotification();
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(notificationMessageRenderer.render(notification, 1))
                .willReturn(new PushMessage("t", "b", Map.of("type", "RECORD_LIKED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willReturn(new PushSendResult(List.of()));

        // when
        deliverPushService.deliverBestEffort(notification);

        // then
        assertThat(pushFailedCount(NotificationType.RECORD_LIKED)).isZero();
    }

    @Test
    @DisplayName("발송 포트가 예외를 던지면 해당 타입의 푸시 실패 카운터가 1 증가하고 메서드는 정상 반환한다")
    void shouldIncrementFailedCounterAndReturnNormally_whenSendPushPortThrows() {
        // given
        Notification notification = likeNotification();
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(notificationMessageRenderer.render(notification, 1))
                .willReturn(new PushMessage("t", "b", Map.of("type", "RECORD_LIKED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willThrow(new PushSendException("FCM down", new RuntimeException("boom")));

        // when / then
        assertThatCode(() -> deliverPushService.deliverBestEffort(notification)).doesNotThrowAnyException();
        assertThat(pushFailedCount(NotificationType.RECORD_LIKED)).isEqualTo(1.0);
        assertThat(pushFailedCount(NotificationType.COMMENT_CREATED)).isZero();
    }

    @Test
    @DisplayName("발송 포트가 예외를 던져도 메서드는 정상 반환하고 토큰을 비활성화하지 않는다")
    void shouldReturnNormallyWithoutDeactivating_whenSendPushPortThrows() {
        // given
        Notification notification = likeNotification();
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(notificationMessageRenderer.render(notification, 1))
                .willReturn(new PushMessage("t", "b", Map.of("type", "RECORD_LIKED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willThrow(new PushSendException("FCM down", new RuntimeException("boom")));

        // when / then
        assertThatCode(() -> deliverPushService.deliverBestEffort(notification)).doesNotThrowAnyException();
        then(updateUserDevicePort).should(never()).deactivate(any());
    }

    @Test
    @DisplayName("설정 조회처럼 발송 이전 단계가 예외를 던져도 밖으로 전파되지 않는다")
    void shouldSwallowException_whenEarlyStepFails() {
        // given
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willThrow(new IllegalStateException("db down"));

        // when / then
        assertThatCode(() -> deliverPushService.deliverBestEffort(likeNotification())).doesNotThrowAnyException();
        then(sendPushPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("성취 묶음은 첫 원소와 묶음 크기로 렌더링해 푸시를 한 번만 보낸다")
    void shouldSendOncePerBundleRenderedWithSize_whenBundleHasThree() {
        // given
        Notification tier = achievement(201L, NotificationType.TIER_PROMOTED);
        Notification band = achievement(202L, NotificationType.LEADERBOARD_BAND_ENTERED);
        Notification pb = achievement(203L, NotificationType.PERSONAL_BEST_UPDATED);
        Map<String, String> data = Map.of("type", "TIER_PROMOTED", "notificationId", "201");
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(notificationMessageRenderer.render(tier, 3))
                .willReturn(new PushMessage("티어 승급", "실버 III 티어로 승급했습니다! 외 2건", data));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willReturn(new PushSendResult(List.of()));

        // when
        deliverPushService.deliverBundleBestEffort(List.of(tier, band, pb));

        // then
        then(sendPushPort).should().send(List.of("tok-ok"), "티어 승급", "실버 III 티어로 승급했습니다! 외 2건", data);
        then(notificationMessageRenderer).should(never()).render(eq(band), anyInt());
        then(notificationMessageRenderer).should(never()).render(eq(pb), anyInt());
    }

    @Test
    @DisplayName("성취가 1건이면 묶음 크기 1로 렌더링한 본문을 그대로 보낸다")
    void shouldSendRenderedBodyAsIs_whenBundleHasOne() {
        // given
        Notification tier = achievement(201L, NotificationType.TIER_PROMOTED);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(notificationMessageRenderer.render(tier, 1))
                .willReturn(new PushMessage("티어 승급", "실버 III 티어로 승급했습니다!", Map.of("type", "TIER_PROMOTED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willReturn(new PushSendResult(List.of()));

        // when
        deliverPushService.deliverBundleBestEffort(List.of(tier));

        // then
        then(sendPushPort).should().send(anyList(), anyString(), org.mockito.ArgumentMatchers.eq(
                "실버 III 티어로 승급했습니다!"), anyMap());
    }

    @Test
    @DisplayName("빈 묶음이면 설정도 조회하지 않고 끝난다")
    void shouldDoNothing_whenBundleEmpty() {
        // when
        deliverPushService.deliverBundleBestEffort(List.of());

        // then
        then(loadNotificationSettingsPort).shouldHaveNoInteractions();
        then(sendPushPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("묶음 발송이 실패하면 대표 알림 타입의 실패 카운터를 올리고 예외를 밖으로 내보내지 않는다")
    void shouldCountFailureForRepresentative_whenBundleSendFails() {
        // given
        Notification band = achievement(202L, NotificationType.LEADERBOARD_BAND_ENTERED);
        Notification pb = achievement(203L, NotificationType.PERSONAL_BEST_UPDATED);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(notificationMessageRenderer.render(band, 2))
                .willReturn(new PushMessage("t", "b", Map.of("type", "LEADERBOARD_BAND_ENTERED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willThrow(new PushSendException("FCM down", new RuntimeException("boom")));

        // when / then
        assertThatCode(() -> deliverPushService.deliverBundleBestEffort(List.of(band, pb)))
                .doesNotThrowAnyException();
        assertThat(pushFailedCount(NotificationType.LEADERBOARD_BAND_ENTERED)).isEqualTo(1.0);
        assertThat(pushFailedCount(NotificationType.PERSONAL_BEST_UPDATED)).isZero();
    }

    @Test
    @DisplayName("수신자가 푸시를 꺼 두었으면 묶음도 발송하지 않는다")
    void shouldNotSendBundle_whenPushDisabled() {
        // given
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID))
                .willReturn(Optional.of(NotificationSettings.of(RECIPIENT_ID, false, true, true, true, true, true, true)));

        // when
        deliverPushService.deliverBundleBestEffort(List.of(achievement(201L, NotificationType.TIER_PROMOTED)));

        // then
        then(loadUserDevicePort).shouldHaveNoInteractions();
        then(sendPushPort).shouldHaveNoInteractions();
        then(achievementPushCounterPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("창 안의 성취 푸시가 상한을 넘으면 렌더링·발송 없이 끝나고 상한 카운터를 올린다")
    void shouldSkipPush_whenAchievementCountExceedsLimit() {
        // given
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(achievementPushCounterPort.incrementInWindow(RECIPIENT_ID, THROTTLE_WINDOW)).willReturn(4L);

        // when
        deliverPushService.deliverBundleBestEffort(List.of(achievement(201L, NotificationType.TIER_PROMOTED)));

        // then
        then(notificationMessageRenderer).shouldHaveNoInteractions();
        then(sendPushPort).shouldHaveNoInteractions();
        assertThat(pushThrottledCount()).isEqualTo(1.0);
        assertThat(pushFailedCount(NotificationType.TIER_PROMOTED)).isZero();
    }

    @Test
    @DisplayName("창 안의 성취 푸시가 상한과 같으면 보낸다")
    void shouldSendPush_whenAchievementCountEqualsLimit() {
        // given
        Notification tier = achievement(201L, NotificationType.TIER_PROMOTED);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(achievementPushCounterPort.incrementInWindow(RECIPIENT_ID, THROTTLE_WINDOW)).willReturn(3L);
        given(notificationMessageRenderer.render(tier, 1))
                .willReturn(new PushMessage("t", "b", Map.of("type", "TIER_PROMOTED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willReturn(new PushSendResult(List.of()));

        // when
        deliverPushService.deliverBundleBestEffort(List.of(tier));

        // then
        then(sendPushPort).should().send(List.of("tok-ok"), "t", "b", Map.of("type", "TIER_PROMOTED"));
        assertThat(pushThrottledCount()).isZero();
    }

    @Test
    @DisplayName("상한 저장소가 실패하면 상한 없이 성취 푸시를 보낸다")
    void shouldSendWithoutLimit_whenCounterFails() {
        // given
        Notification tier = achievement(201L, NotificationType.TIER_PROMOTED);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(achievementPushCounterPort.incrementInWindow(RECIPIENT_ID, THROTTLE_WINDOW))
                .willThrow(new IllegalStateException("redis down"));
        given(notificationMessageRenderer.render(tier, 1))
                .willReturn(new PushMessage("t", "b", Map.of("type", "TIER_PROMOTED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willReturn(new PushSendResult(List.of()));

        // when
        deliverPushService.deliverBundleBestEffort(List.of(tier));

        // then
        then(sendPushPort).should().send(anyList(), anyString(), anyString(), anyMap());
        assertThat(pushFailedCount(NotificationType.TIER_PROMOTED)).isZero();
    }

    @Test
    @DisplayName("성취가 아닌 알림은 상한을 세지 않는다")
    void shouldNotCount_whenNotAchievement() {
        // given
        Notification notification = likeNotification();
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(List.of("tok-ok"));
        given(notificationMessageRenderer.render(notification, 1))
                .willReturn(new PushMessage("t", "b", Map.of("type", "RECORD_LIKED")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap()))
                .willReturn(new PushSendResult(List.of()));

        // when
        deliverPushService.deliverBestEffort(notification);

        // then
        then(achievementPushCounterPort).shouldHaveNoInteractions();
        then(sendPushPort).should().send(anyList(), anyString(), anyString(), anyMap());
    }

    private double pushThrottledCount() {
        return meterRegistry.get("notification.push.throttled").counter().count();
    }

    private static Notification achievement(Long id, NotificationType type) {
        return Notification.of(id, RECIPIENT_ID, null, type, null, null, null, Map.of(), type.name() + ":" + id,
                false, Instant.parse("2026-10-21T00:00:00Z"));
    }

    private double pushFailedCount(NotificationType type) {
        return meterRegistry.get("notification.push.failed").tag("type", type.name()).counter().count();
    }

    @Test
    @DisplayName("회차 알림은 성취 푸시 제한을 거치지 않고 보낸다")
    void shouldSendWithoutAchievementLimit_whenDeliveringContestNotification() {
        // given
        Notification notification = Notification.of(101L, RECIPIENT_ID, null, NotificationType.CONTEST_VOTING_ENDING_SOON,
                null, null, null, 12L, Map.of("rank", "23", "hoursLeft", "6"), "CONTEST_VOTING_ENDING_SOON:12:1", false,
                Instant.parse("2026-09-23T00:00:00Z"));
        List<String> tokens = List.of("tok-ok");
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(loadUserDevicePort.findActiveTokens(RECIPIENT_ID)).willReturn(tokens);
        given(notificationMessageRenderer.render(notification, 1)).willReturn(new PushMessage(
                "투표 마감까지 6시간", "지금 내 후보는 23위예요.", Map.of("type", "CONTEST_VOTING_ENDING_SOON")));
        given(sendPushPort.send(anyList(), anyString(), anyString(), anyMap())).willReturn(new PushSendResult(List.of()));

        // when
        deliverPushService.deliverBestEffort(notification);

        // then
        then(sendPushPort).should().send(tokens, "투표 마감까지 6시간", "지금 내 후보는 23위예요.",
                Map.of("type", "CONTEST_VOTING_ENDING_SOON"));
        then(achievementPushCounterPort).shouldHaveNoInteractions();
    }

    private static Notification likeNotification() {
        return Notification.of(100L, RECIPIENT_ID, ACTOR_ID, NotificationType.RECORD_LIKED,
                10L, null, null, null, "RECORD_LIKED:77", false, Instant.parse("2026-09-23T00:00:00Z"));
    }
}
