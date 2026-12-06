package com.limbing.limbing.notification.internal.adapter.in.event;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.experiment.Experiment;
import com.limbing.limbing.experiment.ExperimentApi;
import com.limbing.limbing.experiment.ExposureContext;
import com.limbing.limbing.experiment.Variant;
import com.limbing.limbing.notification.internal.application.dto.NotificationCommand;
import com.limbing.limbing.notification.internal.application.service.CreateNotificationService;
import com.limbing.limbing.notification.internal.application.service.DeliverPushService;
import com.limbing.limbing.notification.internal.config.NotificationAsyncConfig;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.RankAchievementsUnlockedEvent;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 한 평가의 랭크 성취를 성취별 인앱 알림과 묶음 푸시 1건으로 만든다 (RANK-008).
 *
 * <p>트랜잭션·실패 처리 방식은 {@link RecordInteractionNotificationListener} 와 같다. 재발행되면 이미 만든 성취는
 * dedup 키(같은 occurrenceKey)에 걸려 empty 가 되므로, 새로 만든 알림만 묶어 보낸다 — 전부 이미 있으면 푸시도 없다.
 *
 * <p>성취 알림 실험(rank_achievement_notification_v1)의 control 군이면 인앱·푸시를 모두 만들지 않는다. 평가·스냅샷은
 * rank 에서 이미 끝났으므로 실험이 끝나 전원 treatment 로 바뀌어도 밀린 알림이 한꺼번에 나가지 않는다. 군 배정(=노출
 * 기록)은 맨 앞에서 한다 — 알림 설정 OFF 처럼 뒤에서 걸러지는 사용자도 배정된 군으로 분석해야(intent-to-treat)
 * 군 간 구성이 같아진다.
 *
 * <p>노출 메트릭:
 * <ul>
 *   <li>{@code rank.achievement.publish.to.push} — rank 평가 시각에서 푸시 호출 직전까지의 지연(NFR-C03)</li>
 *   <li>{@code rank.achievement.notification.suppressed{reason}} — 알림을 만들지 않고 넘긴 이벤트 수</li>
 * </ul>
 */
@Slf4j
@Component
class RankAchievementNotificationListener {

    static final String PUBLISH_TO_PUSH_TIMER = "rank.achievement.publish.to.push";
    static final String SUPPRESSED_COUNTER = "rank.achievement.notification.suppressed";
    static final String EXPOSURE_KINDS_ATTRIBUTE = "kinds";

    private final CreateNotificationService createNotificationService;
    private final DeliverPushService deliverPushService;
    private final ExperimentApi experimentApi;
    private final Timer publishToPushTimer;
    private final Counter suppressedByExperimentControl;

    RankAchievementNotificationListener(CreateNotificationService createNotificationService,
                                        DeliverPushService deliverPushService,
                                        ExperimentApi experimentApi,
                                        MeterRegistry meterRegistry) {
        this.createNotificationService = createNotificationService;
        this.deliverPushService = deliverPushService;
        this.experimentApi = experimentApi;
        this.suppressedByExperimentControl = Counter.builder(SUPPRESSED_COUNTER)
                .description("랭크 성취 이벤트를 받았지만 알림을 만들지 않고 넘긴 수")
                .tag("reason", "experiment_control")
                .register(meterRegistry);
        // p99 를 Prometheus histogram_quantile 로 구한다. 목표(10초)를 넘는 꼬리까지 보이도록 상한을 넉넉히 둔다.
        this.publishToPushTimer = Timer.builder(PUBLISH_TO_PUSH_TIMER)
                .description("랭크 성취 평가 시각부터 묶음 푸시 호출 직전까지 걸린 시간")
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(10))
                .maximumExpectedValue(Duration.ofSeconds(60))
                .register(meterRegistry);
    }

    @Async(NotificationAsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener
    public void handle(RankAchievementsUnlockedEvent event) {
        if (assignVariant(event) == Variant.CONTROL) {
            log.debug("[notification] rank achievement suppressed by experiment control: userId={}", event.userId());
            suppressedByExperimentControl.increment();
            return;
        }
        List<Notification> created = new ArrayList<>();
        // 묶음 중간의 create 가 예외로 끊기면 앞서 저장된 알림은 재발행 때 dedup 으로 걸러져 푸시에 담기지 않는다.
        // 인앱 알림이 source of truth 이고 푸시는 best-effort 라 수용한다.
        for (RankAchievement achievement : byPriority(event.achievements())) {
            NotificationCommand command = RankAchievementPayloadMapper.toCommand(event.userId(), achievement);
            createOrRethrow(command, event).ifPresent(created::add);
        }
        if (created.isEmpty()) {
            return;
        }
        publishToPushTimer.record(Duration.between(event.evaluatedAt(), Instant.now()));
        deliverPushService.deliverBundleBestEffort(created);
    }

    private Variant assignVariant(RankAchievementsUnlockedEvent event) {
        try {
            ExposureContext context = new ExposureContext(
                    event.achievements().getFirst().occurrenceKey(),
                    event.evaluatedAt(),
                    Map.of(EXPOSURE_KINDS_ATTRIBUTE, kindsOf(event.achievements())));
            return experimentApi.assign(Experiment.RANK_ACHIEVEMENT_NOTIFICATION, event.userId(), context);
        } catch (RuntimeException e) {
            // 비동기라 호출자에게 전파되지 않는다. 다시 던져 publication 을 미완료로 남기고, 조용히 사라지지 않도록 남긴다.
            log.error("[notification] failed to assign experiment variant: event={}", event, e);
            throw e;
        }
    }

    /** rank 가 보낸 순서 그대로다. 이름은 알림 유형과 같다. */
    private static List<String> kindsOf(List<RankAchievement> achievements) {
        return achievements.stream()
                .map(achievement -> RankAchievementPayloadMapper.typeOf(achievement).name())
                .toList();
    }

    /** 안정 정렬이라 같은 우선순위(여러 세그먼트 보드)는 rank 가 보낸 순서를 유지한다. */
    private static List<RankAchievement> byPriority(List<RankAchievement> achievements) {
        List<RankAchievement> sorted = new ArrayList<>(achievements);
        sorted.sort(Comparator.comparingInt(RankAchievement::priority));
        return sorted;
    }

    private Optional<Notification> createOrRethrow(NotificationCommand command, Object event) {
        try {
            return createNotificationService.create(command);
        } catch (RuntimeException e) {
            // 비동기라 호출자에게 전파되지 않는다. 조용히 사라지지 않도록 남긴다.
            log.error("[notification] failed to create: dedupKey={}, event={}", command.dedupKey(), event, e);
            throw e;
        }
    }
}
