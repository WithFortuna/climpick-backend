package com.limbing.limbing.record.internal.service;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;

import com.limbing.limbing.record.internal.dto.ConfirmUploadResponse;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 업로드 확정의 트랜잭션 바깥 계층. 커밋 시점의 세션 version 충돌을 도메인 오류로 바꾼다.
 *
 * <p>트랜잭션을 열지 않는다. 열면 안쪽 서비스가 합류해 커밋이 이 프록시 밖으로 밀려난다.
 */
@Service
@RequiredArgsConstructor
public class RecordConfirmFacadeService {

    private final RecordConfirmService recordConfirmService;

    public ConfirmUploadResponse confirmUpload(Long userId, Long recordId) {
        try {
            return recordConfirmService.confirmUpload(userId, recordId);
        } catch (ConcurrencyFailureException e) {
            // 같은 세션을 겹쳐 고친 세션 수정(PUT)이 먼저 커밋했거나, 기록 행 락과 세션 행 갱신 순서가 엇갈려
            // 데드락 희생자가 됐다. 어느 쪽이든 이쪽은 통째로 롤백됐고 확정은 멱등하니 다시 보내면 된다.
            throw new RecordBusinessException(RecordErrorType.WORKOUT_SESSION_CONFLICT, e);
        }
    }
}
