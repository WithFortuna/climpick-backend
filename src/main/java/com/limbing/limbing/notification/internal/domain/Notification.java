package com.limbing.limbing.notification.internal.domain;

import java.time.Instant;
import java.util.Map;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class Notification {

    private Long id;

    private Long recipientUserId;

    private Long actorUserId;

    private NotificationType type;

    private Long recordId;

    private Long commentId;

    private Long crewId;

    private Long contestRoundId;

    /** 성취 알림의 딥링크 식별자, 회차 알림의 문구 인자(문자열 값). 다른 유형은 빈 맵이다. */
    private Map<String, String> payload;

    private String dedupKey;

    private boolean read;

    private Instant createdAt;

    public static Notification create(Long recipientUserId, Long actorUserId, NotificationType type,
                                      Long recordId, Long commentId, Long crewId, String dedupKey) {
        return create(recipientUserId, actorUserId, type, recordId, commentId, crewId, Map.of(), dedupKey);
    }

    public static Notification create(Long recipientUserId, Long actorUserId, NotificationType type,
                                      Long recordId, Long commentId, Long crewId, Map<String, String> payload,
                                      String dedupKey) {
        return Notification.builder()
            .recipientUserId(recipientUserId)
            .actorUserId(actorUserId)
            .type(type)
            .recordId(recordId)
            .commentId(commentId)
            .crewId(crewId)
            .payload(copyOrEmpty(payload))
            .dedupKey(dedupKey)
            .read(false)
            .build();
    }

    public static Notification createForContest(Long recipientUserId, NotificationType type, Long contestRoundId,
                                                Map<String, String> payload, String dedupKey) {
        return Notification.builder()
            .recipientUserId(recipientUserId)
            .type(type)
            .contestRoundId(contestRoundId)
            .payload(copyOrEmpty(payload))
            .dedupKey(dedupKey)
            .read(false)
            .build();
    }

    public static Notification of(Long id, Long recipientUserId, Long actorUserId, NotificationType type,
                                  Long recordId, Long commentId, Long crewId, String dedupKey,
                                  boolean read, Instant createdAt) {
        return of(id, recipientUserId, actorUserId, type, recordId, commentId, crewId, Map.of(), dedupKey,
            read, createdAt);
    }

    public static Notification of(Long id, Long recipientUserId, Long actorUserId, NotificationType type,
                                  Long recordId, Long commentId, Long crewId, Map<String, String> payload,
                                  String dedupKey, boolean read, Instant createdAt) {
        return of(id, recipientUserId, actorUserId, type, recordId, commentId, crewId, null, payload, dedupKey,
            read, createdAt);
    }

    public static Notification of(Long id, Long recipientUserId, Long actorUserId, NotificationType type,
                                  Long recordId, Long commentId, Long crewId, Long contestRoundId,
                                  Map<String, String> payload, String dedupKey, boolean read, Instant createdAt) {
        return Notification.builder()
            .id(id)
            .recipientUserId(recipientUserId)
            .actorUserId(actorUserId)
            .type(type)
            .recordId(recordId)
            .commentId(commentId)
            .crewId(crewId)
            .contestRoundId(contestRoundId)
            .payload(copyOrEmpty(payload))
            .dedupKey(dedupKey)
            .read(read)
            .createdAt(createdAt)
            .build();
    }

    private static Map<String, String> copyOrEmpty(Map<String, String> payload) {
        return payload == null ? Map.of() : Map.copyOf(payload);
    }

    public boolean isOwnedBy(Long userId) {
        return recipientUserId.equals(userId);
    }

    public void markRead() {
        this.read = true;
    }
}
