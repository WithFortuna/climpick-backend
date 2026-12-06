package com.limbing.limbing.notification.internal.application.service;

import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.notification.internal.application.dto.NotificationCommand;
import com.limbing.limbing.notification.internal.application.port.out.LoadNotificationSettingsPort;
import com.limbing.limbing.notification.internal.application.port.out.SaveNotificationPort;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationSettings;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 이벤트 리스너가 부르는 알림 생성. 자기 행동·차단·수신자 설정으로 걸러낸 뒤 dedup 유니크 제약 아래 저장한다.
 *
 * <p>리스너에는 트랜잭션이 없으므로 여기서 여는 트랜잭션이 최상위다 — 비동기 스레드에서 새 트랜잭션으로 돈다.
 */
@Service
@RequiredArgsConstructor
public class CreateNotificationService {

    private final UserApi userApi;
    private final LoadNotificationSettingsPort loadNotificationSettingsPort;
    private final SaveNotificationPort saveNotificationPort;

    /** 걸러졌거나 이미 생성된(같은 이벤트의 재처리) 경우 empty. */
    @Transactional
    public Optional<Notification> create(NotificationCommand command) {
        if (Objects.equals(command.actorId(), command.recipientId())) {
            return Optional.empty();
        }
        // 차단이 팔로우·좋아요 자체를 막지 않는 현 구조에서 알림만이라도 걸러낸다.
        // 행위자가 없는 시스템 알림(성취)은 차단 관계를 따질 상대가 없다.
        if (command.actorId() != null && userApi.isBlockedBetween(command.actorId(), command.recipientId())) {
            return Optional.empty();
        }
        // 탈퇴(복구 대기)·정지·파기된 수신자에게는 알림을 만들지 않는다. 좋아요·팔로우 자체는 이 상태를 막지 않는다.
        if (recipientInactive(command)) {
            return Optional.empty();
        }
        NotificationSettings settings = loadNotificationSettingsPort.findByUserId(command.recipientId())
                .orElseGet(() -> NotificationSettings.defaults(command.recipientId()));
        if (!settings.allows(command.type().category())) {
            return Optional.empty();
        }
        return saveNotificationPort.saveIfAbsent(Notification.create(
                command.recipientId(),
                command.actorId(),
                command.type(),
                command.recordId(),
                command.commentId(),
                command.crewId(),
                command.payload(),
                command.dedupKey()));
    }

    private boolean recipientInactive(NotificationCommand command) {
        return !userApi.isActive(command.recipientId());
    }
}
