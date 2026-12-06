package com.limbing.limbing.record.internal.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.limbing.limbing.record.internal.domain.WorkoutSession;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordMarkingFacadeService 단위 테스트")
class RecordMarkingFacadeServiceTest {

    private static final Long RECORD_ID = 10L;
    private static final String VIDEO_URL = "https://cdn/records/video-10_web.mp4";
    private static final String THUMBNAIL_URL = "https://cdn/thumbnails/video-10.jpg";

    @Mock
    private RecordMarkingService inner;

    @InjectMocks
    private RecordMarkingFacadeService facade;

    @Test
    @DisplayName("완료 반영이 세션 수정과 겹쳐 롤백되면 그 자리에서 다시 반영한다")
    void shouldRetryCompletion_whenSessionVersionConflicts() {
        // given
        willThrow(conflict()).willDoNothing()
                .given(inner).markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL);

        // when
        facade.markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL);

        // then
        then(inner).should(times(2)).markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL);
    }

    @Test
    @DisplayName("실패 반영이 세션 수정과 겹쳐 롤백되면 그 자리에서 다시 반영한다")
    void shouldRetryFailure_whenSessionVersionConflicts() {
        // given
        willThrow(conflict()).willDoNothing()
                .given(inner).markFailedIfProcessing(RECORD_ID);

        // when
        facade.markFailedIfProcessing(RECORD_ID);

        // then
        then(inner).should(times(2)).markFailedIfProcessing(RECORD_ID);
    }

    @Test
    @DisplayName("충돌이 계속되면 재시도를 멈추고 마지막 충돌을 그대로 던진다")
    void shouldRethrowConflict_whenRetriesExhausted() {
        // given
        willThrow(conflict()).given(inner).markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL);

        // when & then
        assertThatThrownBy(() -> facade.markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        then(inner).should(times(4)).markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL);
    }

    @Test
    @DisplayName("세션 충돌이 아닌 실패는 다시 시도하지 않는다")
    void shouldNotRetry_whenFailureIsNotConcurrencyConflict() {
        // given
        willThrow(new RecordBusinessException(RecordErrorType.INVALID_RECORD_STATUS))
                .given(inner).markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL);

        // when & then
        assertThatThrownBy(() -> facade.markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL))
                .isInstanceOf(RecordBusinessException.class);
        then(inner).should(times(1)).markCompleted(RECORD_ID, VIDEO_URL, THUMBNAIL_URL);
    }

    private static ObjectOptimisticLockingFailureException conflict() {
        return new ObjectOptimisticLockingFailureException(WorkoutSession.class, 501L);
    }
}
