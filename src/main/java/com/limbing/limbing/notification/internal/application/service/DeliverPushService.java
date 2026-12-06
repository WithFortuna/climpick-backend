package com.limbing.limbing.notification.internal.application.service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.limbing.limbing.notification.internal.application.dto.PushMessage;
import com.limbing.limbing.notification.internal.application.port.out.AchievementPushCounterPort;
import com.limbing.limbing.notification.internal.application.port.out.LoadNotificationSettingsPort;
import com.limbing.limbing.notification.internal.application.port.out.LoadUserDevicePort;
import com.limbing.limbing.notification.internal.application.port.out.PushSendResult;
import com.limbing.limbing.notification.internal.application.port.out.SendPushPort;
import com.limbing.limbing.notification.internal.application.port.out.UpdateUserDevicePort;
import com.limbing.limbing.notification.internal.config.AchievementPushThrottleProperties;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationCategory;
import com.limbing.limbing.notification.internal.domain.NotificationSettings;
import com.limbing.limbing.notification.internal.domain.NotificationType;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 생성된 알림의 best-effort 푸시. 인앱 알림 행이 source of truth 이고 푸시는 놓쳐도 되므로
 * 어떤 예외도 밖으로 내보내지 않는다 — 리스너로 전파되면 이벤트가 재발행되는데, 재발행은 dedup 에 걸려
 * 알림도 푸시도 다시 만들지 않으니 의미가 없다.
 *
 * <p>트랜잭션을 열지 않는다. FCM 호출이 DB 커넥션을 붙잡고 있으면 안 되기 때문이며,
 * 설정·토큰 조회와 무효 토큰 비활성화는 각 어댑터가 자기 짧은 트랜잭션으로 처리한다.
 *
 * <p>성취 푸시는 사용자별 고정 창 상한({@link AchievementPushThrottleProperties})을 넘으면 보내지 않는다. 상한 저장소가
 * 실패하면 상한 없이 보낸다 — 상한은 몰림을 줄이는 보조 장치라 그 장애로 푸시가 막히면 안 된다.
 *
 * <p>노출 메트릭:
 * <ul>
 *   <li>{@code notification_push_failed_total{type=...}} — 예외로 끝난 푸시 시도 수. 로그는 흡수되어 묻히기 쉬우므로
 *   지속 증가를 이 카운터로 감지한다.</li>
 *   <li>{@code notification_push_throttled_total} — 상한에 걸려 보내지 않은 성취 푸시 수</li>
 * </ul>
 */
@Slf4j
@Service
public class DeliverPushService {

    private final LoadNotificationSettingsPort loadNotificationSettingsPort;
    private final LoadUserDevicePort loadUserDevicePort;
    private final NotificationMessageRenderer notificationMessageRenderer;
    private final SendPushPort sendPushPort;
    private final UpdateUserDevicePort updateUserDevicePort;
    private final AchievementPushCounterPort achievementPushCounterPort;
    private final AchievementPushThrottleProperties achievementPushThrottleProperties;
    private final Map<NotificationType, Counter> pushFailedCounters = new EnumMap<>(NotificationType.class);
    private final Counter pushThrottledCounter;

    public DeliverPushService(LoadNotificationSettingsPort loadNotificationSettingsPort,
                              LoadUserDevicePort loadUserDevicePort,
                              NotificationMessageRenderer notificationMessageRenderer,
                              SendPushPort sendPushPort,
                              UpdateUserDevicePort updateUserDevicePort,
                              AchievementPushCounterPort achievementPushCounterPort,
                              AchievementPushThrottleProperties achievementPushThrottleProperties,
                              MeterRegistry meterRegistry) {
        this.loadNotificationSettingsPort = loadNotificationSettingsPort;
        this.loadUserDevicePort = loadUserDevicePort;
        this.notificationMessageRenderer = notificationMessageRenderer;
        this.sendPushPort = sendPushPort;
        this.updateUserDevicePort = updateUserDevicePort;
        this.achievementPushCounterPort = achievementPushCounterPort;
        this.achievementPushThrottleProperties = achievementPushThrottleProperties;
        // 타입마다 0 으로 선등록한다 — 첫 실패 전에도 시계열이 존재해야
        // 대시보드·알림이 "실패 0"과 "메트릭 없음(계측 누락·미기동)"을 구분할 수 있다.
        for (NotificationType type : NotificationType.values()) {
            pushFailedCounters.put(type, Counter.builder("notification.push.failed")
                    .tag("type", type.name())
                    .description("예외로 끝난 best-effort 푸시 시도 수 — 지속 증가하면 FCM 연동이 죽은 상태다")
                    .register(meterRegistry));
        }
        this.pushThrottledCounter = Counter.builder("notification.push.throttled")
                .description("사용자별 상한에 걸려 보내지 않은 성취 푸시 수")
                .register(meterRegistry);
    }

    public void deliverBestEffort(Notification notification) {
        deliver(notification, 1);
    }

    /**
     * 한 수신자에게 함께 생긴 알림 묶음을 푸시 1건으로 보낸다. 첫 원소가 대표로 제목·본문·data 를 정하므로
     * 호출 측이 우선순위 순으로 넘긴다. 2건 이상이면 렌더러가 본문 끝에 나머지 건수를 붙인다.
     */
    public void deliverBundleBestEffort(List<Notification> bundle) {
        if (bundle.isEmpty()) {
            return;
        }
        deliver(bundle.get(0), bundle.size());
    }

    private void deliver(Notification representative, int bundleSize) {
        try {
            Long recipientUserId = representative.getRecipientUserId();
            NotificationSettings settings = loadNotificationSettingsPort.findByUserId(recipientUserId)
                    .orElseGet(() -> NotificationSettings.defaults(recipientUserId));
            if (!settings.isPushEnabled()) {
                return;
            }
            List<String> tokens = loadUserDevicePort.findActiveTokens(recipientUserId);
            if (tokens.isEmpty()) {
                return;
            }
            if (exceedsAchievementLimit(representative)) {
                pushThrottledCounter.increment();
                return;
            }
            PushMessage message = notificationMessageRenderer.render(representative, bundleSize);
            PushSendResult result = sendPushPort.send(tokens, message.title(), message.body(), message.data());
            result.invalidTokens().forEach(updateUserDevicePort::deactivate);
        } catch (RuntimeException e) {
            pushFailedCounters.get(representative.getType()).increment();
            log.warn("[notification] push delivery failed (best-effort, in-app notification already saved): "
                    + "notificationId={}, type={}, recipientId={}, bundleSize={}",
                    representative.getId(), representative.getType(), representative.getRecipientUserId(),
                    bundleSize, e);
        }
    }

    /** 실제로 보낼 수 있는 시도만 센다 — 푸시를 껐거나 기기가 없는 사용자는 앞에서 이미 끝났다. */
    private boolean exceedsAchievementLimit(Notification representative) {
        if (representative.getType().category() != NotificationCategory.ACHIEVEMENT) {
            return false;
        }
        try {
            long count = achievementPushCounterPort.incrementInWindow(representative.getRecipientUserId(),
                    achievementPushThrottleProperties.window());
            return count > achievementPushThrottleProperties.maxCount();
        } catch (RuntimeException e) {
            log.warn("[notification] achievement push limit check failed, sending without limit: recipientId={}",
                    representative.getRecipientUserId(), e);
            return false;
        }
    }
}
