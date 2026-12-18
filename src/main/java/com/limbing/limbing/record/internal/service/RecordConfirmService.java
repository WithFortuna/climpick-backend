package com.limbing.limbing.record.internal.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.dto.ConfirmUploadResponse;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.statistics.StatisticsChangedPublisher;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] RECORD-001 (2차) 업로드 확정 및 상태 전이 담당 서비스.
 *
 * 기록 생성({@link RecordRegistrationService})과 분리하여, 업로드 확정(PENDING -> PROCESSING)과
 * 후처리 작업 요청(outbox 적재)만 책임진다. 이미 확정된 기록에 다시 온 확정은 멱등하게 현재 상태를 돌려준다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecordConfirmService {

    private final RecordRepository recordRepository;
    private final RecordProcessingOutboxService outboxService;
    private final StatisticsChangedPublisher statisticsChangedPublisher;
    private final WorkoutSessionVersionGuard workoutSessionVersionGuard;

    /**
     * RECORD-001 (2차) 업로드 확정. 클라이언트의 "업로드 완료"를 받아 상태를 PROCESSING 으로 전이한다.
     */
    @Transactional
    public ConfirmUploadResponse confirmUpload(Long userId, Long recordId) {
        Record record = recordRepository.findByIdForUpdate(recordId)
                .orElseThrow(() -> new RecordBusinessException(RecordErrorType.RECORD_NOT_FOUND));

        if (!record.isOwnedBy(userId)) {
            throw new RecordBusinessException(RecordErrorType.RECORD_FORBIDDEN);
        }

        if (record.isAlreadyConfirmed()) {
            return new ConfirmUploadResponse(record.getId(), record.getStatus());
        }

        workoutSessionVersionGuard.joinVersionCheck(record);
        record.startProcessing();

        outboxService.enqueue(record.getId(), record.getObjectKey());

        // 이 전이(PENDING→PROCESSING)만으로는 통계가 바뀌지 않는다 — 모집단은 COMPLETED 뿐이라
        // 실제 진입은 RecordMarkingService.markCompleted 다. 재업로드로 COMPLETED 였던 기록이
        // PENDING 을 거쳐 여기로 들어오는 경로가 있어 방어적으로 함께 버린다.
        statisticsChangedPublisher.publish(record.getUserId());

        return new ConfirmUploadResponse(record.getId(), record.getStatus());
    }
}
