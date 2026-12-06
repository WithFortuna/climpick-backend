package com.limbing.limbing.record.internal.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.limbing.limbing.record.RecordPublishedEvent;
import com.limbing.limbing.record.RecordUnpublishedEvent;
import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordClassification;
import com.limbing.limbing.record.internal.domain.WorkoutSessionPlacement;
import com.limbing.limbing.user.PublicRecordCountChangedEvent;

@ExtendWith(MockitoExtension.class)
class RecordPublicationEventPublisherTest {

    private static final Long RECORD_ID = 10L;
    private static final Long OWNER_ID = 1L;
    private static final Long GYM_ID = 1L;
    private static final Long GYM_DIFFICULTY_ID = 7L;
    private static final LocalDate CLIMB_DATE = LocalDate.of(2026, 10, 20);

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Test
    @DisplayName("공개 기록을 삭제하면 비공개 전환 이벤트와 공개 영상 수 감소 이벤트를 함께 발행한다")
    void shouldPublishRecordUnpublishedEvent_whenPublishedRecordDeleted() {
        // given
        RecordPublicationEventPublisher publisher = new RecordPublicationEventPublisher(eventPublisher);
        Record record = publishedRecord();
        record.delete(Instant.now());

        // when
        publisher.publishIfChanged(record, true);

        // then
        then(eventPublisher).should().publishEvent(PublicRecordCountChangedEvent.unpublished(OWNER_ID));
        then(eventPublisher).should().publishEvent(new RecordUnpublishedEvent(RECORD_ID, OWNER_ID));
    }

    @Test
    @DisplayName("공개 기록의 영상을 교체하면 비공개 전환 이벤트를 발행한다")
    void shouldPublishRecordUnpublishedEvent_whenPublishedRecordVideoReplaced() {
        // given
        RecordPublicationEventPublisher publisher = new RecordPublicationEventPublisher(eventPublisher);
        Record record = publishedRecord();
        record.replaceVideo("records/video-10-new.mp4");

        // when
        publisher.publishIfChanged(record, true);

        // then
        then(eventPublisher).should().publishEvent(new RecordUnpublishedEvent(RECORD_ID, OWNER_ID));
    }

    @Test
    @DisplayName("기록이 공개 상태가 되면 비공개 전환 이벤트는 발행하지 않는다")
    void shouldNotPublishRecordUnpublishedEvent_whenRecordBecomesPublished() {
        // given
        RecordPublicationEventPublisher publisher = new RecordPublicationEventPublisher(eventPublisher);
        Record record = pendingRecord();
        record.startProcessing();
        record.markCompleted("records/video-10_web.mp4", "thumbnails/video-10.jpg");

        // when
        publisher.publishIfChanged(record, false);

        // then
        then(eventPublisher).should().publishEvent(PublicRecordCountChangedEvent.published(OWNER_ID));
        then(eventPublisher).should(never()).publishEvent(any(RecordUnpublishedEvent.class));
    }

    @Test
    @DisplayName("기록이 공개 상태가 되면 암장·난이도·등반일을 담은 공개 전환 이벤트를 발행한다")
    void shouldPublishRecordPublishedEvent_whenRecordBecomesPublished() {
        // given
        RecordPublicationEventPublisher publisher = new RecordPublicationEventPublisher(eventPublisher);
        Record record = pendingRecord();
        record.startProcessing();
        record.markCompleted("records/video-10_web.mp4", "thumbnails/video-10.jpg");

        // when
        publisher.publishIfChanged(record, false);

        // then
        then(eventPublisher).should().publishEvent(
                new RecordPublishedEvent(RECORD_ID, OWNER_ID, GYM_ID, GYM_DIFFICULTY_ID, CLIMB_DATE));
    }

    @Test
    @DisplayName("영상 없이 확정된 기록은 공개 조건을 채우지 못해 공개 전환 이벤트를 발행하지 않는다")
    void shouldNotPublishRecordPublishedEvent_whenCompletedWithoutVideo() {
        // given
        RecordPublicationEventPublisher publisher = new RecordPublicationEventPublisher(eventPublisher);
        Record record = Record.createWithoutVideo(OWNER_ID,
                new RecordClassification(GYM_ID, null, GYM_DIFFICULTY_ID, 1L, 100L, false),
                WorkoutSessionPlacement.none(), null, CLIMB_DATE, "내용", 1);

        // when
        publisher.publishIfChanged(record, false);

        // then
        then(eventPublisher).should(never()).publishEvent(any(RecordPublishedEvent.class));
    }

    @Test
    @DisplayName("공개 기록이 비공개가 되면 공개 전환 이벤트는 발행하지 않는다")
    void shouldNotPublishRecordPublishedEvent_whenPublishedRecordDeleted() {
        // given
        RecordPublicationEventPublisher publisher = new RecordPublicationEventPublisher(eventPublisher);
        Record record = publishedRecord();
        record.delete(Instant.now());

        // when
        publisher.publishIfChanged(record, true);

        // then
        then(eventPublisher).should(never()).publishEvent(any(RecordPublishedEvent.class));
    }

    @Test
    @DisplayName("공개 여부가 그대로면 아무 이벤트도 발행하지 않는다")
    void shouldPublishNothing_whenPublicationUnchanged() {
        // given
        RecordPublicationEventPublisher publisher = new RecordPublicationEventPublisher(eventPublisher);
        Record record = pendingRecord();
        record.delete(Instant.now());

        // when
        publisher.publishIfChanged(record, false);

        // then
        then(eventPublisher).shouldHaveNoInteractions();
    }

    private Record pendingRecord() {
        Record record = Record.createPending(OWNER_ID,
                new RecordClassification(GYM_ID, null, GYM_DIFFICULTY_ID, 1L, 100L, false),
                WorkoutSessionPlacement.none(), null, CLIMB_DATE, "내용", 1, "records/video-10.mp4");
        ReflectionTestUtils.setField(record, "id", RECORD_ID);
        return record;
    }

    private Record publishedRecord() {
        Record record = pendingRecord();
        record.startProcessing();
        record.markCompleted("records/video-10_web.mp4", "thumbnails/video-10.jpg");
        return record;
    }
}
