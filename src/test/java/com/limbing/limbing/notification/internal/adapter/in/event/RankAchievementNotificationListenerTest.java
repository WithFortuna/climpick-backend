package com.limbing.limbing.notification.internal.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.experiment.Experiment;
import com.limbing.limbing.experiment.ExperimentApi;
import com.limbing.limbing.experiment.ExposureContext;
import com.limbing.limbing.experiment.Variant;
import com.limbing.limbing.notification.internal.application.dto.NotificationCommand;
import com.limbing.limbing.notification.internal.application.service.CreateNotificationService;
import com.limbing.limbing.notification.internal.application.service.DeliverPushService;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;
import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.RankAchievementsUnlockedEvent;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
@DisplayName("RankAchievementNotificationListener 단위 테스트")
class RankAchievementNotificationListenerTest {

    private static final Long USER_ID = 7L;

    @Mock
    private CreateNotificationService createNotificationService;
    @Mock
    private DeliverPushService deliverPushService;
    @Mock
    private ExperimentApi experimentApi;

    private SimpleMeterRegistry meterRegistry;
    private RankAchievementNotificationListener listener;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        listener = new RankAchievementNotificationListener(
                createNotificationService, deliverPushService, experimentApi, meterRegistry);
    }

    @Test
    @DisplayName("성취를 우선순위(티어 > 리더보드 > 세그먼트 > PB) 순으로 만들고, 만든 알림을 그 순서로 묶어 한 번 푸시한다")
    void shouldCreateInPriorityOrderAndPushBundleOnce_whenEventHasThreeAchievements() {
        // given - rank 가 우선순위와 다른 순서로 보내도 정렬된다
        assignTo(Variant.TREATMENT);
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, Instant.now(), List.of(
                pb(), band(), tier()));
        given(createNotificationService.create(any(NotificationCommand.class)))
                .willAnswer(invocation -> Optional.of(toNotification(invocation.getArgument(0))));

        // when
        listener.handle(event);

        // then
        ArgumentCaptor<NotificationCommand> commands = ArgumentCaptor.captor();
        then(createNotificationService).should(org.mockito.Mockito.times(3)).create(commands.capture());
        assertThat(commands.getAllValues()).extracting(NotificationCommand::type).containsExactly(
                NotificationType.TIER_PROMOTED, NotificationType.LEADERBOARD_BAND_ENTERED,
                NotificationType.PERSONAL_BEST_UPDATED);
        ArgumentCaptor<List<Notification>> bundle = ArgumentCaptor.captor();
        then(deliverPushService).should().deliverBundleBestEffort(bundle.capture());
        assertThat(bundle.getValue()).extracting(Notification::getType).containsExactly(
                NotificationType.TIER_PROMOTED, NotificationType.LEADERBOARD_BAND_ENTERED,
                NotificationType.PERSONAL_BEST_UPDATED);
        then(deliverPushService).should(never()).deliverBestEffort(any());
        assertThat(meterRegistry.get(RankAchievementNotificationListener.PUBLISH_TO_PUSH_TIMER).timer().count())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("이미 만든 성취(재발행)는 묶음에서 빠지고 새로 만든 것만 푸시한다")
    void shouldPushOnlyNewlyCreated_whenSomeAlreadyExist() {
        // given
        assignTo(Variant.TREATMENT);
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, Instant.now(), List.of(
                tier(), band()));
        given(createNotificationService.create(any(NotificationCommand.class))).willAnswer(invocation -> {
            NotificationCommand command = invocation.getArgument(0);
            return command.type() == NotificationType.TIER_PROMOTED
                    ? Optional.empty()
                    : Optional.of(toNotification(command));
        });

        // when
        listener.handle(event);

        // then
        ArgumentCaptor<List<Notification>> bundle = ArgumentCaptor.captor();
        then(deliverPushService).should().deliverBundleBestEffort(bundle.capture());
        assertThat(bundle.getValue()).extracting(Notification::getType)
                .containsExactly(NotificationType.LEADERBOARD_BAND_ENTERED);
    }

    @Test
    @DisplayName("새로 만든 알림이 없으면(전부 dedup·설정 OFF) 푸시하지 않고 지연도 기록하지 않는다")
    void shouldNotPush_whenNothingCreated() {
        // given
        assignTo(Variant.TREATMENT);
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, Instant.now(), List.of(tier()));
        given(createNotificationService.create(any(NotificationCommand.class))).willReturn(Optional.empty());

        // when
        listener.handle(event);

        // then
        then(deliverPushService).shouldHaveNoInteractions();
        assertThat(meterRegistry.get(RankAchievementNotificationListener.PUBLISH_TO_PUSH_TIMER).timer().count())
                .isZero();
    }

    @Test
    @DisplayName("생성이 실패하면 예외를 다시 던져 재발행 대상으로 남기고 푸시하지 않는다")
    void shouldRethrowAndNotPush_whenCreateFails() {
        // given
        assignTo(Variant.TREATMENT);
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, Instant.now(), List.of(tier()));
        willThrow(new IllegalStateException("db down")).given(createNotificationService).create(any());

        // when / then
        assertThatThrownBy(() -> listener.handle(event)).isInstanceOf(IllegalStateException.class);
        then(deliverPushService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("성취 알림 실험의 control 군이면 인앱 알림도 푸시도 만들지 않고 억제 수를 센다")
    void shouldCreateNothingAndCountSuppressed_whenUserInExperimentControl() {
        // given
        assignTo(Variant.CONTROL);
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, Instant.now(), List.of(
                tier(), band(), pb()));

        // when
        listener.handle(event);

        // then
        then(createNotificationService).shouldHaveNoInteractions();
        then(deliverPushService).shouldHaveNoInteractions();
        assertThat(meterRegistry.get(RankAchievementNotificationListener.SUPPRESSED_COUNTER)
                .tag("reason", "experiment_control").counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.get(RankAchievementNotificationListener.PUBLISH_TO_PUSH_TIMER).timer().count())
                .isZero();
    }

    @Test
    @DisplayName("성취 알림 실험의 treatment 군이면 기존대로 알림을 만들고 억제 수는 0 이다")
    void shouldCreateAndPushAsBefore_whenUserInExperimentTreatment() {
        // given
        assignTo(Variant.TREATMENT);
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, Instant.now(), List.of(tier()));
        given(createNotificationService.create(any(NotificationCommand.class)))
                .willAnswer(invocation -> Optional.of(toNotification(invocation.getArgument(0))));

        // when
        listener.handle(event);

        // then
        then(createNotificationService).should().create(any(NotificationCommand.class));
        then(deliverPushService).should().deliverBundleBestEffort(anyList());
        assertThat(meterRegistry.get(RankAchievementNotificationListener.SUPPRESSED_COUNTER)
                .tag("reason", "experiment_control").counter().count()).isZero();
    }

    @Test
    @DisplayName("실험 노출을 rank 가 보낸 순서의 성취 종류·첫 성취의 발생 키·평가 시각으로 기록한 뒤 알림을 만든다")
    void shouldAssignWithExposureContextBeforeCreating_whenAchievementsUnlocked() {
        // given - 우선순위 정렬 전 순서
        assignTo(Variant.TREATMENT);
        Instant evaluatedAt = Instant.parse("2026-10-21T03:04:05Z");
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, evaluatedAt, List.of(
                pb(), tier()));
        given(createNotificationService.create(any(NotificationCommand.class)))
                .willAnswer(invocation -> Optional.of(toNotification(invocation.getArgument(0))));

        // when
        listener.handle(event);

        // then
        ArgumentCaptor<ExposureContext> context = ArgumentCaptor.captor();
        InOrder inOrder = inOrder(experimentApi, createNotificationService);
        then(experimentApi).should(inOrder).assign(eq(Experiment.RANK_ACHIEVEMENT_NOTIFICATION), eq(USER_ID),
                context.capture());
        then(createNotificationService).should(inOrder, times(2)).create(any(NotificationCommand.class));
        assertThat(context.getValue().dedupKey()).isEqualTo(pb().occurrenceKey());
        assertThat(context.getValue().occurredAt()).isEqualTo(evaluatedAt);
        assertThat(context.getValue().attributes())
                .containsEntry("kinds", List.of("PERSONAL_BEST_UPDATED", "TIER_PROMOTED"));
    }

    @Test
    @DisplayName("실험 배정(노출 기록)이 실패하면 예외를 다시 던져 재발행 대상으로 남기고 알림을 만들지 않는다")
    void shouldRethrowAndCreateNothing_whenAssignFails() {
        // given
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(USER_ID, Instant.now(), List.of(tier()));
        willThrow(new IllegalStateException("db down")).given(experimentApi)
                .assign(eq(Experiment.RANK_ACHIEVEMENT_NOTIFICATION), eq(USER_ID), any(ExposureContext.class));

        // when & then
        assertThatThrownBy(() -> listener.handle(event)).isInstanceOf(IllegalStateException.class);
        then(createNotificationService).shouldHaveNoInteractions();
        then(deliverPushService).shouldHaveNoInteractions();
    }

    private void assignTo(Variant variant) {
        given(experimentApi.assign(eq(Experiment.RANK_ACHIEVEMENT_NOTIFICATION), eq(USER_ID),
                any(ExposureContext.class))).willReturn(variant);
    }

    private static RankAchievement tier() {
        return new RankAchievement.TierPromoted("7:1", "SILVER", 3, new BigDecimal("200.0"));
    }

    private static RankAchievement band() {
        return new RankAchievement.LeaderboardBandEntered("7:1", 100, 88L);
    }

    private static RankAchievement pb() {
        return new RankAchievement.PersonalBestUpdated("7:1", 7, 9L, "V5", 55L, LocalDate.of(2026, 10, 20));
    }

    private static Notification toNotification(NotificationCommand command) {
        return Notification.of(1L, command.recipientId(), command.actorId(), command.type(), command.recordId(),
                null, null, Map.copyOf(command.payload()), command.dedupKey(), false, Instant.now());
    }
}
