package com.limbing.limbing.notification.internal.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.notification.internal.application.dto.NotificationCommand;
import com.limbing.limbing.notification.internal.application.port.out.LoadNotificationSettingsPort;
import com.limbing.limbing.notification.internal.application.port.out.SaveNotificationPort;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationSettings;
import com.limbing.limbing.notification.internal.domain.NotificationType;
import com.limbing.limbing.user.UserApi;

@ExtendWith(MockitoExtension.class)
@DisplayName("CreateNotificationService 단위 테스트")
class CreateNotificationServiceTest {

    @Mock
    private UserApi userApi;
    @Mock
    private LoadNotificationSettingsPort loadNotificationSettingsPort;
    @Mock
    private SaveNotificationPort saveNotificationPort;

    @InjectMocks
    private CreateNotificationService createNotificationService;

    private static final Long RECIPIENT_ID = 1L;
    private static final Long ACTOR_ID = 2L;

    @Test
    @DisplayName("행위자가 수신자 본인이면 차단·설정을 보지 않고 생성하지 않는다")
    void shouldSkip_whenActorIsRecipient() {
        // given
        NotificationCommand command = likeCommand(RECIPIENT_ID, RECIPIENT_ID);

        // when
        Optional<Notification> created = createNotificationService.create(command);

        // then
        assertThat(created).isEmpty();
        then(userApi).shouldHaveNoInteractions();
        then(loadNotificationSettingsPort).shouldHaveNoInteractions();
        then(saveNotificationPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("두 사용자 사이에 차단 관계가 있으면 생성하지 않는다")
    void shouldSkip_whenBlockedBetween() {
        // given
        given(userApi.isBlockedBetween(ACTOR_ID, RECIPIENT_ID)).willReturn(true);

        // when
        Optional<Notification> created = createNotificationService.create(likeCommand(RECIPIENT_ID, ACTOR_ID));

        // then
        assertThat(created).isEmpty();
        then(loadNotificationSettingsPort).shouldHaveNoInteractions();
        then(saveNotificationPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("수신자가 탈퇴·정지·파기 상태면 설정을 보지 않고 생성하지 않는다")
    void shouldSkip_whenRecipientIsNotActive() {
        // given
        given(userApi.isBlockedBetween(ACTOR_ID, RECIPIENT_ID)).willReturn(false);
        given(userApi.isActive(RECIPIENT_ID)).willReturn(false);

        // when
        Optional<Notification> created = createNotificationService.create(likeCommand(RECIPIENT_ID, ACTOR_ID));

        // then
        assertThat(created).isEmpty();
        then(loadNotificationSettingsPort).shouldHaveNoInteractions();
        then(saveNotificationPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("수신자가 해당 카테고리를 꺼 두었으면 생성하지 않는다")
    void shouldSkip_whenCategoryDisabledByRecipient() {
        // given
        given(userApi.isBlockedBetween(ACTOR_ID, RECIPIENT_ID)).willReturn(false);
        given(userApi.isActive(RECIPIENT_ID)).willReturn(true);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID))
                .willReturn(Optional.of(NotificationSettings.of(RECIPIENT_ID, true, false, true, true, true, true, true)));

        // when
        Optional<Notification> created = createNotificationService.create(likeCommand(RECIPIENT_ID, ACTOR_ID));

        // then
        assertThat(created).isEmpty();
        then(saveNotificationPort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("설정 행이 없으면 전부 ON 인 기본값으로 판정해 생성한다")
    void shouldCreate_whenSettingsRowMissing() {
        // given
        given(userApi.isBlockedBetween(ACTOR_ID, RECIPIENT_ID)).willReturn(false);
        given(userApi.isActive(RECIPIENT_ID)).willReturn(true);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(saveNotificationPort.saveIfAbsent(any(Notification.class)))
                .willAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        // when
        Optional<Notification> created = createNotificationService.create(likeCommand(RECIPIENT_ID, ACTOR_ID));

        // then
        assertThat(created).isPresent();
    }

    @Test
    @DisplayName("dedup 키가 이미 존재하면(같은 이벤트 재처리) empty 를 돌려준다")
    void shouldReturnEmpty_whenDedupKeyAlreadyExists() {
        // given
        given(userApi.isBlockedBetween(ACTOR_ID, RECIPIENT_ID)).willReturn(false);
        given(userApi.isActive(RECIPIENT_ID)).willReturn(true);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(saveNotificationPort.saveIfAbsent(any(Notification.class))).willReturn(Optional.empty());

        // when
        Optional<Notification> created = createNotificationService.create(likeCommand(RECIPIENT_ID, ACTOR_ID));

        // then
        assertThat(created).isEmpty();
    }

    @Test
    @DisplayName("필터를 모두 통과하면 커맨드의 필드를 그대로 실은 알림을 저장한다")
    void shouldSaveNotificationWithCommandFields_whenAllowed() {
        // given
        NotificationCommand command = new NotificationCommand(
                RECIPIENT_ID, ACTOR_ID, NotificationType.REPLY_CREATED, 10L, 20L, null, "REPLY_CREATED:20");
        given(userApi.isBlockedBetween(ACTOR_ID, RECIPIENT_ID)).willReturn(false);
        given(userApi.isActive(RECIPIENT_ID)).willReturn(true);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID))
                .willReturn(Optional.of(NotificationSettings.defaults(RECIPIENT_ID)));
        given(saveNotificationPort.saveIfAbsent(any(Notification.class)))
                .willAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        // when
        Optional<Notification> created = createNotificationService.create(command);

        // then
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        then(saveNotificationPort).should().saveIfAbsent(captor.capture());
        Notification saved = captor.getValue();
        assertThat(created).contains(saved);
        assertThat(saved.getRecipientUserId()).isEqualTo(RECIPIENT_ID);
        assertThat(saved.getActorUserId()).isEqualTo(ACTOR_ID);
        assertThat(saved.getType()).isEqualTo(NotificationType.REPLY_CREATED);
        assertThat(saved.getRecordId()).isEqualTo(10L);
        assertThat(saved.getCommentId()).isEqualTo(20L);
        assertThat(saved.getCrewId()).isNull();
        assertThat(saved.getDedupKey()).isEqualTo("REPLY_CREATED:20");
        assertThat(saved.isRead()).isFalse();
    }

    @Test
    @DisplayName("행위자가 없는 성취 알림은 차단 검사를 건너뛰고 payload 를 실어 저장한다")
    void shouldSkipBlockCheckAndSavePayload_whenActorIsNull() {
        // given
        Map<String, String> payload = Map.of("tier", "SILVER", "division", "3");
        NotificationCommand command = new NotificationCommand(RECIPIENT_ID, null, NotificationType.TIER_PROMOTED,
                null, null, null, payload, "TIER_PROMOTED:1:5");
        given(userApi.isActive(RECIPIENT_ID)).willReturn(true);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID)).willReturn(Optional.empty());
        given(saveNotificationPort.saveIfAbsent(any(Notification.class)))
                .willAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        // when
        Optional<Notification> created = createNotificationService.create(command);

        // then
        then(userApi).should(never()).isBlockedBetween(any(), any());
        assertThat(created).isPresent();
        assertThat(created.get().getActorUserId()).isNull();
        assertThat(created.get().getPayload()).isEqualTo(payload);
    }

    @Test
    @DisplayName("수신자가 성취 카테고리를 꺼 두었으면 성취 알림을 생성하지 않는다")
    void shouldSkip_whenAchievementDisabledByRecipient() {
        // given
        NotificationCommand command = new NotificationCommand(RECIPIENT_ID, null, NotificationType.PERSONAL_BEST_UPDATED,
                10L, null, null, Map.of("scoreValue", "5"), "PERSONAL_BEST_UPDATED:1:5");
        given(userApi.isActive(RECIPIENT_ID)).willReturn(true);
        given(loadNotificationSettingsPort.findByUserId(RECIPIENT_ID))
                .willReturn(Optional.of(NotificationSettings.of(RECIPIENT_ID, true, true, true, true, true, false, true)));

        // when
        Optional<Notification> created = createNotificationService.create(command);

        // then
        assertThat(created).isEmpty();
        then(saveNotificationPort).shouldHaveNoInteractions();
    }

    private static NotificationCommand likeCommand(Long recipientId, Long actorId) {
        return new NotificationCommand(recipientId, actorId, NotificationType.RECORD_LIKED, 10L, null, null,
                "RECORD_LIKED:7");
    }
}
