package com.limbing.limbing.record.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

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
import com.limbing.limbing.record.internal.dto.ConfirmUploadResponse;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.statistics.StatisticsChangedPublisher;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordConfirmService 단위 테스트")
class RecordConfirmServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long RECORD_ID = 10L;
    private static final String OBJECT_KEY = "records/video-10.mp4";

    @Mock
    private RecordRepository recordRepository;
    @Mock
    private RecordProcessingOutboxService outboxService;
    @Mock
    private StatisticsChangedPublisher statisticsChangedPublisher;
    @Mock
    private WorkoutSessionVersionGuard workoutSessionVersionGuard;

    @InjectMocks
    private RecordConfirmService recordConfirmService;

    @Test
    @DisplayName("PENDING 기록은 PROCESSING 으로 전이하고 outbox 적재·통계 변경 발행을 수행한다")
    void shouldStartProcessingAndEnqueueOutbox_whenRecordIsPending() {
        // given
        Record record = pendingRecord();
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.of(record));

        // when
        ConfirmUploadResponse response = recordConfirmService.confirmUpload(USER_ID, RECORD_ID);

        // then
        assertThat(record.getStatus()).isEqualTo(RecordStatus.PROCESSING);
        assertThat(response.recordId()).isEqualTo(RECORD_ID);
        assertThat(response.status()).isEqualTo(RecordStatus.PROCESSING);
        then(outboxService).should().enqueue(RECORD_ID, OBJECT_KEY);
        then(statisticsChangedPublisher).should().publish(USER_ID);
    }

    @Test
    @DisplayName("PENDING 기록을 확정하면 기록이 속한 세션을 version 검사에 참여시킨다")
    void shouldJoinSessionVersionCheck_whenPendingRecordConfirmed() {
        // given
        Record record = pendingRecord();
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.of(record));

        // when
        recordConfirmService.confirmUpload(USER_ID, RECORD_ID);

        // then
        then(workoutSessionVersionGuard).should().joinVersionCheck(record);
    }

    @Test
    @DisplayName("이미 확정된 기록에 다시 온 확정은 세션 version 을 올리지 않는다")
    void shouldNotJoinSessionVersionCheck_whenRecordAlreadyConfirmed() {
        // given
        Record record = processingRecord();
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.of(record));

        // when
        recordConfirmService.confirmUpload(USER_ID, RECORD_ID);

        // then
        then(workoutSessionVersionGuard).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("이미 PROCESSING 인 기록에 다시 온 확정은 상태를 바꾸지 않고 PROCESSING 을 돌려준다")
    void shouldReturnProcessingWithoutSideEffects_whenRecordIsAlreadyProcessing() {
        // given
        Record record = processingRecord();
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.of(record));

        // when
        ConfirmUploadResponse response = recordConfirmService.confirmUpload(USER_ID, RECORD_ID);

        // then
        assertThat(record.getStatus()).isEqualTo(RecordStatus.PROCESSING);
        assertThat(response.recordId()).isEqualTo(RECORD_ID);
        assertThat(response.status()).isEqualTo(RecordStatus.PROCESSING);
        then(outboxService).shouldHaveNoInteractions();
        then(statisticsChangedPublisher).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("COMPLETED 기록에 다시 온 확정은 상태를 바꾸지 않고 COMPLETED 를 돌려준다")
    void shouldReturnCompletedWithoutSideEffects_whenRecordIsCompleted() {
        // given
        Record record = completedRecord();
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.of(record));

        // when
        ConfirmUploadResponse response = recordConfirmService.confirmUpload(USER_ID, RECORD_ID);

        // then
        assertThat(record.getStatus()).isEqualTo(RecordStatus.COMPLETED);
        assertThat(response.status()).isEqualTo(RecordStatus.COMPLETED);
        then(outboxService).shouldHaveNoInteractions();
        then(statisticsChangedPublisher).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("FAILED 기록에 온 확정은 409 RECORD_INVALID_STATUS 를 던진다")
    void shouldThrowInvalidStatus_whenRecordIsFailed() {
        // given
        Record record = processingRecord();
        record.markFailed();
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.of(record));

        // when & then
        assertThatThrownBy(() -> recordConfirmService.confirmUpload(USER_ID, RECORD_ID))
                .isInstanceOfSatisfying(RecordBusinessException.class,
                        e -> assertThat(e.errorType()).isEqualTo(RecordErrorType.INVALID_RECORD_STATUS));
        assertThat(record.getStatus()).isEqualTo(RecordStatus.FAILED);
        then(outboxService).shouldHaveNoInteractions();
        then(statisticsChangedPublisher).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("남의 기록은 이미 확정된 상태여도 403 RECORD_FORBIDDEN 을 먼저 던진다")
    void shouldThrowForbidden_whenRecordIsNotOwned() {
        // given
        Record record = processingRecord();
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.of(record));

        // when & then
        assertThatThrownBy(() -> recordConfirmService.confirmUpload(OTHER_USER_ID, RECORD_ID))
                .isInstanceOfSatisfying(RecordBusinessException.class,
                        e -> assertThat(e.errorType()).isEqualTo(RecordErrorType.RECORD_FORBIDDEN));
        then(outboxService).shouldHaveNoInteractions();
        then(statisticsChangedPublisher).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("존재하지 않는 기록은 404 RECORD_NOT_FOUND 를 던진다")
    void shouldThrowNotFound_whenRecordMissing() {
        // given
        given(recordRepository.findByIdForUpdate(RECORD_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> recordConfirmService.confirmUpload(USER_ID, RECORD_ID))
                .isInstanceOfSatisfying(RecordBusinessException.class,
                        e -> assertThat(e.errorType()).isEqualTo(RecordErrorType.RECORD_NOT_FOUND));
        then(outboxService).shouldHaveNoInteractions();
        then(statisticsChangedPublisher).shouldHaveNoInteractions();
    }

    private Record pendingRecord() {
        Record record = Record.createPending(USER_ID,
                new RecordClassification(1L, null, null, 1L, 100L, false), WorkoutSessionPlacement.none(),
                null, null, "내용", 1, OBJECT_KEY);
        ReflectionTestUtils.setField(record, "id", RECORD_ID);
        return record;
    }

    private Record processingRecord() {
        Record record = pendingRecord();
        record.startProcessing();
        return record;
    }

    private Record completedRecord() {
        Record record = processingRecord();
        record.markCompleted("records/video-10_web.mp4", "thumbnails/video-10.jpg");
        return record;
    }
}
