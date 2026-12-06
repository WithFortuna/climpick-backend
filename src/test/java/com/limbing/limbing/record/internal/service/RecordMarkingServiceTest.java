package com.limbing.limbing.record.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordClassification;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.domain.WorkoutSessionPlacement;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.scheduler.RecordVideoDeletionScheduler;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordProcessingService 단위 테스트")
class RecordMarkingServiceTest {

    private static final Long RECORD_ID = 10L;
    private static final String OBJECT_KEY = "records/video-10.mp4";

    @Mock
    private RecordRepository recordRepository;
    @Mock
    private RecordPublicationEventPublisher recordPublicationEventPublisher;
    @Mock
    private RecordVideoDeletionScheduler recordVideoDeletionScheduler;
    @Mock
    private WorkoutSessionVersionGuard workoutSessionVersionGuard;

    @InjectMocks
    private RecordMarkingService recordMarkingService;

    @Test
    @DisplayName("PROCESSING 기록은 FAILED 로 전이하고 영상/썸네일 삭제를 예약한다")
    void shouldMarkFailedAndScheduleVideoPurge_whenRecordIsProcessing() {
        Record record = processingRecord();
        given(recordRepository.findById(RECORD_ID)).willReturn(Optional.of(record));

        recordMarkingService.markFailedIfProcessing(RECORD_ID);

        assertThat(record.getStatus()).isEqualTo(RecordStatus.FAILED);
        then(recordVideoDeletionScheduler).should()
                .scheduleFailedVideoPurge(RECORD_ID, record.getVideoUrl());
    }

    @Test
    @DisplayName("PENDING 기록은 지연 도착한 실패 신호로 전이·삭제 예약하지 않는다")
    void shouldNotMarkFailedNorSchedulePurge_whenRecordIsPending() {
        Record record = pendingRecord();
        given(recordRepository.findById(RECORD_ID)).willReturn(Optional.of(record));

        recordMarkingService.markFailedIfProcessing(RECORD_ID);

        assertThat(record.getStatus()).isEqualTo(RecordStatus.PENDING);
        then(recordVideoDeletionScheduler).should(never()).scheduleFailedVideoPurge(anyLong(), anyString());
    }

    @Test
    @DisplayName("COMPLETED 기록은 지연 도착한 실패 신호로 전이·삭제 예약하지 않는다")
    void shouldNotMarkFailedNorSchedulePurge_whenRecordIsCompleted() {
        Record record = processingRecord();
        record.markCompleted("records/video-10_web.mp4", "thumbnails/video-10.jpg");
        given(recordRepository.findById(RECORD_ID)).willReturn(Optional.of(record));

        recordMarkingService.markFailedIfProcessing(RECORD_ID);

        assertThat(record.getStatus()).isEqualTo(RecordStatus.COMPLETED);
        then(recordVideoDeletionScheduler).should(never()).scheduleFailedVideoPurge(anyLong(), anyString());
    }

    @Test
    @DisplayName("PROCESSING 기록을 FAILED 로 전이하면 기록이 속한 세션을 version 검사에 참여시킨다")
    void shouldJoinSessionVersionCheck_whenProcessingRecordMarkedFailed() {
        // given
        Record record = processingRecord();
        given(recordRepository.findById(RECORD_ID)).willReturn(Optional.of(record));

        // when
        recordMarkingService.markFailedIfProcessing(RECORD_ID);

        // then
        then(workoutSessionVersionGuard).should().joinVersionCheck(record);
    }

    @Test
    @DisplayName("지연 도착한 실패 신호로 전이하지 않으면 세션 version 을 올리지 않는다")
    void shouldNotJoinSessionVersionCheck_whenLateFailureSignalIgnored() {
        // given
        Record record = pendingRecord();
        given(recordRepository.findById(RECORD_ID)).willReturn(Optional.of(record));

        // when
        recordMarkingService.markFailedIfProcessing(RECORD_ID);

        // then
        then(workoutSessionVersionGuard).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("기록이 없으면 예외 없이 아무 것도 하지 않는다")
    void shouldDoNothing_whenRecordNotFound() {
        given(recordRepository.findById(RECORD_ID)).willReturn(Optional.empty());

        recordMarkingService.markFailedIfProcessing(RECORD_ID);

        then(recordVideoDeletionScheduler).shouldHaveNoInteractions();
    }

    private Record pendingRecord() {
        Record record = Record.createPending(1L,
                new RecordClassification(1L, null, null, 1L, 100L, false), WorkoutSessionPlacement.none(), null, null, "내용", 1, OBJECT_KEY);
        ReflectionTestUtils.setField(record, "id", RECORD_ID);
        return record;
    }

    private Record processingRecord() {
        Record record = pendingRecord();
        record.startProcessing();
        return record;
    }
}
