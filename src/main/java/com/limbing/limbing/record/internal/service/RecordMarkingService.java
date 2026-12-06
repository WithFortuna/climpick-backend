package com.limbing.limbing.record.internal.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.service.ProblemAttemptCountSynchronizer.RecordSnapShot;
import com.limbing.limbing.record.internal.scheduler.RecordVideoDeletionScheduler;
import com.limbing.limbing.record.internal.event.rating.RatingPopulationChangedPublisher;
import com.limbing.limbing.record.internal.statistics.cache.StatisticsCacheEvictor;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 비동기 후처리 결과를 DB 에 반영하는 짧은 트랜잭션 서비스.
 *
 * 다운로드/FFmpeg/업로드 같은 장시간 작업은 트랜잭션 밖(RecordVideoPostProcessor)에서 수행하고,
 * 그 결과(성공/실패)만 이 서비스의 짧은 트랜잭션으로 커밋한다 → DB 커넥션을 오래 점유하지 않는다.
 */
@Service
@RequiredArgsConstructor
public class RecordMarkingService {

    private final RecordRepository recordRepository;
    private final RecordPublicationEventPublisher recordPublicationEventPublisher;
    private final ProblemAttemptCountSynchronizer problemAttemptCountSynchronizer;
    private final RecordVideoDeletionScheduler recordVideoDeletionScheduler;
    private final StatisticsCacheEvictor statisticsCacheEvictor;
    private final RatingPopulationChangedPublisher ratingPopulationChangedPublisher;
    private final WorkoutSessionVersionGuard workoutSessionVersionGuard;

    /**
     * 통계 모집단(COMPLETED)에 기록이 실제로 들어오는 지점이다. 업로드 확정(PENDING→PROCESSING)이 아니라
     * 여기서 처음 집계에 잡히므로 통계 캐시 무효화도 여기에 있어야 한다.
     */
    @Transactional
    public void markCompleted(Long recordId, String videoUrl, String thumbnailUrl) {
        Record record = recordRepository.findById(recordId)
                .orElseThrow(() -> new RecordBusinessException(RecordErrorType.RECORD_NOT_FOUND));
        boolean publishedBefore = record.isPublished();
        RecordSnapShot attemptsBefore = problemAttemptCountSynchronizer.snapshot(record);

        workoutSessionVersionGuard.joinVersionCheck(record);
        record.markCompleted(videoUrl, thumbnailUrl);

        recordPublicationEventPublisher.publishIfChanged(record, publishedBefore);
        problemAttemptCountSynchronizer.syncIfChanged(attemptsBefore, record);
        statisticsCacheEvictor.evict(record.getUserId());
        // 레이팅 모집단('영상 있는 완등')에 들어오는 유일한 지점이다 — 등록·배치 등록은 PENDING 이거나
        ratingPopulationChangedPublisher.publish(record.getUserId());
    }

    /** COMPLETED 에서도 호출될 수 있는 멱등 전이라 모집단에서 빠질 수 있다. */
    @Transactional
    public void markFailed(Long recordId) {
        recordRepository.findById(recordId).ifPresent(record -> {
			RecordSnapShot attemptsBefore = problemAttemptCountSynchronizer.snapshot(record);
            record.markFailed();
			problemAttemptCountSynchronizer.syncIfChanged(attemptsBefore, record);
            statisticsCacheEvictor.evict(record.getUserId());
            ratingPopulationChangedPublisher.publish(record.getUserId());
        });
    }

    /**
     * PROCESSING 에서만 전이하므로 통계 캐시를 건드리지 않는다 — PROCESSING 은 애초에 모집단(COMPLETED)에
     * 들어간 적이 없어 무효화할 것이 없다.
     *
     * <p>PROCESSING 상태일 때만 FAILED 로 전이한다.
     * 지연 도착한 실패 신호가 재업로드(PENDING)·완료(COMPLETED) 등 이후 상태를 덮어쓰지 않도록 가드한다.
     *
     * <p>전이 성공 시 원본 영상과 실패 전 업로드됐을 수 있는 산출물(썸네일·트랜스코딩본)을
     * 유예 기간 뒤 물리 삭제하도록 예약한다. 같은 트랜잭션에 참여하므로 상태 전이와 삭제 예약은 원자적으로 커밋된다.
     */
    @Transactional
    public void markFailedIfProcessing(Long recordId) {
        recordRepository.findById(recordId)
                .filter(record -> record.getStatus() == RecordStatus.PROCESSING)
                .ifPresent(record -> {
                    workoutSessionVersionGuard.joinVersionCheck(record);
                    record.markFailed();
                    recordVideoDeletionScheduler.scheduleFailedVideoPurge(record.getId(), record.getVideoUrl());
                });
    }
}
