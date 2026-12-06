package com.limbing.limbing.record.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.RecordPublishedEvent;
import com.limbing.limbing.record.RecordUnpublishedEvent;
import com.limbing.limbing.user.PublicRecordCountChangedEvent;
import com.limbing.limbing.record.internal.domain.Record;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 기록이 공개 상태를 드나들 때만 공개 여부 전이 이벤트를 발행한다.
 *
 * <p>전이 종류마다 따로 판단하면 빠뜨리기 쉬우므로, 변경 전후의 공개 여부를 비교해
 * 실제로 달라진 경우에만 발행한다. 삭제·영상 교체 경로가 모두 이 판정 지점을 거치므로
 * 비공개 전환 이벤트도 여기서 내야 누락 경로가 없다.
 */
@Component
@RequiredArgsConstructor
public class RecordPublicationEventPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public void publishIfChanged(Record record, boolean publishedBefore) {
        boolean publishedAfter = record.isPublished();
        if (publishedBefore == publishedAfter) {
            return;
        }
        if (publishedAfter) {
            eventPublisher.publishEvent(PublicRecordCountChangedEvent.published(record.getUserId()));
            eventPublisher.publishEvent(new RecordPublishedEvent(record.getId(), record.getUserId(),
                    record.getGymId(), record.getGymDifficultyId(), record.getClimbDate()));
            return;
        }
        eventPublisher.publishEvent(PublicRecordCountChangedEvent.unpublished(record.getUserId()));
        eventPublisher.publishEvent(new RecordUnpublishedEvent(record.getId(), record.getUserId()));
    }
}
