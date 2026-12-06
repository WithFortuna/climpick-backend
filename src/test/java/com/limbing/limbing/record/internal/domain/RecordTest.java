package com.limbing.limbing.record.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

class RecordTest {

    private static final Long USER_ID = 1L;
    private static final LocalDate CLIMB_DATE = LocalDate.of(2026, 7, 1);
    private static final RecordClassification CLASSIFICATION =
            new RecordClassification(10L, null, null, 20L, null, false);

    @Test
    @DisplayName("PENDING 으로 생성된 기록은 생성 시점을 PENDING 진입 시각으로 갖는다")
    void shouldSetPendingSince_whenCreatedPending() {
        // given
        Instant before = Instant.now();

        // when
        Record record = pendingRecord("records/original.mp4");

        // then
        assertThat(record.getStatus()).isEqualTo(RecordStatus.PENDING);
        assertThat(record.getPendingSince()).isBetween(before, Instant.now());
    }

    @Test
    @DisplayName("영상 없이 등록된 기록은 PENDING 을 거치지 않아 PENDING 진입 시각이 없다")
    void shouldNotSetPendingSince_whenCreatedWithoutVideo() {
        // when
        Record record = Record.createWithoutVideo(USER_ID, CLASSIFICATION, WorkoutSessionPlacement.none(),
                ClimbResult.SUCCESS, CLIMB_DATE, null, 1);

        // then
        assertThat(record.getStatus()).isEqualTo(RecordStatus.COMPLETED);
        assertThat(record.getPendingSince()).isNull();
    }

    @Test
    @DisplayName("완료된 기록의 영상을 교체하면 PENDING 진입 시각이 교체 시점으로 갱신된다")
    void shouldRefreshPendingSince_whenVideoReplaced() {
        // given
        Record record = pendingRecord("records/original.mp4");
        record.startProcessing();
        record.markCompleted("https://cdn.example.com/records/original.mp4",
                "https://cdn.example.com/records/original.jpg");
        Instant beforeReplace = Instant.now();

        // when
        record.replaceVideo("records/replaced.mp4");

        // then
        assertThat(record.getStatus()).isEqualTo(RecordStatus.PENDING);
        assertThat(record.getPendingSince()).isBetween(beforeReplace, Instant.now());
    }

    @Test
    @DisplayName("업로드 전(PENDING) 기록도 영상을 교체해 새 업로드 대상 키를 받는다")
    void shouldReplaceVideo_whenPending() {
        // given
        Record record = pendingRecord("records/original.mp4");

        // when
        record.replaceVideo("records/replaced.mp4");

        // then
        assertThat(record.getStatus()).isEqualTo(RecordStatus.PENDING);
        assertThat(record.getObjectKey()).isEqualTo("records/replaced.mp4");
    }

    @Test
    @DisplayName("후처리 중(PROCESSING)인 기록은 영상을 교체할 수 없다")
    void shouldRejectReplace_whenProcessing() {
        // given
        Record record = pendingRecord("records/original.mp4");
        record.startProcessing();

        // when & then
        assertThatThrownBy(() -> record.replaceVideo("records/replaced.mp4"))
                .isInstanceOf(RecordBusinessException.class)
                .extracting("errorType")
                .isEqualTo(RecordErrorType.RECORD_NOT_EDITABLE);
        assertThat(record.getObjectKey()).isEqualTo("records/original.mp4");
    }

    @Test
    @DisplayName("기준 시각 이전부터 PENDING 이던 기록만 정리 대상이고, 기준 시각과 같으면 대상에 포함된다")
    void shouldBeStalePending_onlyWhenPendingSinceIsNotAfterThreshold() {
        // given
        Record record = pendingRecord("records/original.mp4");
        Instant pendingSince = record.getPendingSince();

        // when & then
        assertThat(record.isStalePending(pendingSince.plusSeconds(1))).isTrue();
        assertThat(record.isStalePending(pendingSince)).isTrue();
        assertThat(record.isStalePending(pendingSince.minusSeconds(1))).isFalse();
    }

    @Test
    @DisplayName("업로드를 확정했거나 이미 삭제된 기록은 정리 대상이 아니다")
    void shouldNotBeStalePending_whenProcessingOrDeleted() {
        // given
        Record processing = pendingRecord("records/processing.mp4");
        processing.startProcessing();
        Record deleted = pendingRecord("records/deleted.mp4");
        deleted.delete(Instant.now());
        Instant threshold = Instant.now().plusSeconds(60);

        // when & then
        assertThat(processing.isStalePending(threshold)).isFalse();
        assertThat(deleted.isStalePending(threshold)).isFalse();
    }

    @Test
    @DisplayName("삭제된 PENDING 기록은 업로드를 확정할 수 없다")
    void shouldRejectStartProcessing_whenDeleted() {
        // given
        Record record = pendingRecord("records/original.mp4");
        record.delete(Instant.now());

        // when & then
        assertThatThrownBy(record::startProcessing)
                .isInstanceOf(RecordBusinessException.class)
                .extracting("errorType")
                .isEqualTo(RecordErrorType.RECORD_ALREADY_DELETED);
        assertThat(record.getStatus()).isEqualTo(RecordStatus.PENDING);
    }

    private Record pendingRecord(String objectKey) {
        return Record.createPending(USER_ID, CLASSIFICATION, WorkoutSessionPlacement.none(), ClimbResult.SUCCESS,
                CLIMB_DATE, null, 1, objectKey);
    }
}
