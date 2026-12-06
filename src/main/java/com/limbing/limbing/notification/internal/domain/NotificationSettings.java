package com.limbing.limbing.notification.internal.domain;

import com.limbing.limbing.notification.internal.application.dto.UpdateNotificationSettingsRequest;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 사용자별 알림 설정. 행이 없으면 {@link #defaults(Long)} (전부 ON) 로 취급하고,
 * 처음 설정을 바꿀 때 행을 만든다.
 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class NotificationSettings {

    private Long userId;

    /** 푸시 마스터 스위치. OFF 여도 인앱 알림함에는 계속 쌓인다. */
    private boolean pushEnabled;

    private boolean likeEnabled;

    private boolean commentEnabled;

    private boolean followEnabled;

    private boolean crewEnabled;

    private boolean achievementEnabled;
    private boolean contestEnabled;

    public static NotificationSettings defaults(Long userId) {
        return NotificationSettings.builder()
            .userId(userId)
            .pushEnabled(true)
            .likeEnabled(true)
            .commentEnabled(true)
            .followEnabled(true)
            .crewEnabled(true)
            .achievementEnabled(true)
            .contestEnabled(true)
            .build();
    }

    public static NotificationSettings of(Long userId, boolean pushEnabled, boolean likeEnabled,
                                          boolean commentEnabled, boolean followEnabled, boolean crewEnabled,
                                          boolean achievementEnabled, boolean contestEnabled) {
        return NotificationSettings.builder()
            .userId(userId)
            .pushEnabled(pushEnabled)
            .likeEnabled(likeEnabled)
            .commentEnabled(commentEnabled)
            .followEnabled(followEnabled)
            .crewEnabled(crewEnabled)
            .achievementEnabled(achievementEnabled)
            .contestEnabled(contestEnabled)
            .build();
    }

    public boolean allows(NotificationCategory category) {
        return switch (category) {
            case LIKE -> likeEnabled;
            case COMMENT -> commentEnabled;
            case FOLLOW -> followEnabled;
            case CREW -> crewEnabled;
            case ACHIEVEMENT -> achievementEnabled;
            case CONTEST -> contestEnabled;
        };
    }

    /** null 필드는 기존 값을 유지한다(부분 갱신). */
    public NotificationSettings update(UpdateNotificationSettingsRequest request) {
        return NotificationSettings.builder()
            .userId(userId)
            .pushEnabled(orCurrent(request.pushEnabled(), pushEnabled))
            .likeEnabled(orCurrent(request.likeEnabled(), likeEnabled))
            .commentEnabled(orCurrent(request.commentEnabled(), commentEnabled))
            .followEnabled(orCurrent(request.followEnabled(), followEnabled))
            .crewEnabled(orCurrent(request.crewEnabled(), crewEnabled))
            .achievementEnabled(orCurrent(request.achievementEnabled(), achievementEnabled))
            .contestEnabled(orCurrent(request.contestEnabled(), contestEnabled))
            .build();
    }

    private static boolean orCurrent(Boolean requested, boolean current) {
        return requested != null ? requested : current;
    }
}
