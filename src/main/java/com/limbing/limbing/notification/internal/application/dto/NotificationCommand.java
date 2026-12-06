package com.limbing.limbing.notification.internal.application.dto;

import java.util.Map;

import com.limbing.limbing.notification.internal.domain.NotificationType;

/**
 * 알림 1건 생성 요청. 이벤트 → 커맨드 변환(수신자 판정, dedup 키 조립)은 인바운드 이벤트 어댑터가 담당한다.
 *
 * @param actorId  행위자. 시스템이 만든 알림(성취)은 null 이다
 * @param payload  성취 알림의 딥링크 식별자(문자열 값). 다른 유형은 빈 맵
 * @param dedupKey {@code {type}:{행동 단위 식별자}}. 같은 이벤트의 재처리만 막고 새 행동은 막지 않는다
 */
public record NotificationCommand(
        Long recipientId,
        Long actorId,
        NotificationType type,
        Long recordId,
        Long commentId,
        Long crewId,
        Map<String, String> payload,
        String dedupKey
) {

    public NotificationCommand {
        payload = payload == null ? Map.of() : Map.copyOf(payload);
    }

    public NotificationCommand(Long recipientId, Long actorId, NotificationType type,
                               Long recordId, Long commentId, Long crewId, String dedupKey) {
        this(recipientId, actorId, type, recordId, commentId, crewId, Map.of(), dedupKey);
    }

    /** 행동 단위 식별자가 행 PK 하나인 경우. */
    public static String dedupKeyOf(NotificationType type, Long actionRowId) {
        return type.name() + ":" + actionRowId;
    }

    /** 행이 재사용되는 경우(크루 멤버십). 도메인이 기록한 전이 시각을 epoch millis 로 붙여 행동 1건을 특정한다. */
    public static String dedupKeyOf(NotificationType type, Long actionRowId, long transitionEpochMillis) {
        return type.name() + ":" + actionRowId + ":" + transitionEpochMillis;
    }

    /** 발행 모듈이 같은 달성에 대해 항상 같은 값을 주는 발생 키를 갖는 경우(랭크 성취). */
    public static String dedupKeyOf(NotificationType type, String occurrenceKey) {
        return type.name() + ":" + occurrenceKey;
    }
}
