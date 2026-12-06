package com.limbing.limbing.record.internal.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.record.internal.domain.RecordVideoDeletion;
import com.limbing.limbing.record.internal.domain.VideoDeletionStatus;
import com.limbing.video.core.storage.RecordVideoArtifactKeys;
import com.limbing.limbing.record.internal.infra.S3FileStorage;
import com.limbing.limbing.record.internal.repository.RecordVideoDeletionRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordVideoDeletionScheduler 단위 테스트")
class RecordVideoDeletionSchedulerTest {

    private static final Long RECORD_ID = 10L;
    private static final String SOURCE_KEY = "records/video-10.mov";

    @Mock
    private RecordVideoDeletionRepository recordVideoDeletionRepository;
    @Mock
    private S3FileStorage s3FileStorage;

    @Captor
    private ArgumentCaptor<RecordVideoDeletion> deletionCaptor;

    private RecordVideoDeletionScheduler scheduler;

    @BeforeEach
    void setUp() {
        RecordVideoArtifactKeys artifactKeys = new RecordVideoArtifactKeys("");
        scheduler = new RecordVideoDeletionScheduler(
                recordVideoDeletionRepository, s3FileStorage, artifactKeys);
    }

    @Test
    @DisplayName("최종 실패 예약은 원본+파생 썸네일 행과 트랜스코딩 산출물 행, 두 건을 등록한다")
    void shouldScheduleSourceAndDerivedArtifacts_whenFailedVideoPurge() {
        given(s3FileStorage.toObjectKey(SOURCE_KEY)).willReturn(SOURCE_KEY);
        given(s3FileStorage.toObjectKey("thumbnails/video-10.jpg")).willReturn("thumbnails/video-10.jpg");
        given(s3FileStorage.toObjectKey("records/video-10_web.mp4")).willReturn("records/video-10_web.mp4");
        given(s3FileStorage.toObjectKey(null)).willReturn(null);

        scheduler.scheduleFailedVideoPurge(RECORD_ID, SOURCE_KEY);

        then(recordVideoDeletionRepository).should(times(2)).save(deletionCaptor.capture());
        assertThat(deletionCaptor.getAllValues())
                .allSatisfy(deletion -> {
                    assertThat(deletion.getRecordId()).isEqualTo(RECORD_ID);
                    assertThat(deletion.getStatus()).isEqualTo(VideoDeletionStatus.PENDING);
                })
                .extracting(RecordVideoDeletion::getVideoObjectKey, RecordVideoDeletion::getThumbnailObjectKey)
                .containsExactly(
                        tuple(SOURCE_KEY, "thumbnails/video-10.jpg"),
                        tuple("records/video-10_web.mp4", null));
    }

    @Test
    @DisplayName("원본 키가 비어 있으면 아무 행도 등록하지 않는다")
    void shouldScheduleNothing_whenSourceKeyIsBlank() {
        given(s3FileStorage.toObjectKey(null)).willReturn(null);

        scheduler.scheduleFailedVideoPurge(RECORD_ID, null);

        then(recordVideoDeletionRepository).shouldHaveNoInteractions();
    }
}
