package com.limbing.limbing.record.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.limbing.limbing.record.internal.domain.WorkoutSession;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordConfirmFacadeService 단위 테스트")
class RecordConfirmFacadeServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long RECORD_ID = 9001L;

    @Mock
    private RecordConfirmService inner;

    @InjectMocks
    private RecordConfirmFacadeService facade;

    @Test
    @DisplayName("업로드 확정 커밋 때 세션 version 이 어긋나면 세션 충돌 오류로 바꾼다")
    void shouldReportSessionConflict_whenSessionVersionMismatchOnCommit() {
        // given
        given(inner.confirmUpload(USER_ID, RECORD_ID))
                .willThrow(new ObjectOptimisticLockingFailureException(WorkoutSession.class, 501L));

        // when & then
        assertThatThrownBy(() -> facade.confirmUpload(USER_ID, RECORD_ID))
                .isInstanceOf(RecordBusinessException.class)
                .satisfies(e -> assertThat(((RecordBusinessException) e).errorType())
                        .isEqualTo(RecordErrorType.WORKOUT_SESSION_CONFLICT));
    }

    @Test
    @DisplayName("업로드 확정이 세션 수정과 갱신 순서가 엇갈려 데드락 희생자가 되면 세션 충돌 오류로 바꾼다")
    void shouldReportSessionConflict_whenDeadlockVictim() {
        // given
        given(inner.confirmUpload(USER_ID, RECORD_ID))
                .willThrow(new CannotAcquireLockException("Deadlock found when trying to get lock"));

        // when & then
        assertThatThrownBy(() -> facade.confirmUpload(USER_ID, RECORD_ID))
                .isInstanceOf(RecordBusinessException.class)
                .satisfies(e -> assertThat(((RecordBusinessException) e).errorType())
                        .isEqualTo(RecordErrorType.WORKOUT_SESSION_CONFLICT));
    }
}
