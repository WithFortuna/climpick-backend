package com.limbing.limbing.record.internal.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.ProblemResolution;
import com.limbing.limbing.gym.ResolveProblemApi;
import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordClassification;
import com.limbing.limbing.record.internal.domain.WorkoutSessionPlacement;
import com.limbing.limbing.record.internal.dto.UploadUrlRequest;
import com.limbing.limbing.record.internal.dto.UploadUrlResponse;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;
import com.limbing.limbing.record.internal.infra.PresignedUrlGenerator;
import com.limbing.limbing.record.internal.infra.PresignedUrlGenerator.PresignedUpload;
import com.limbing.limbing.record.internal.infra.VideoUploadTargetFactory;
import com.limbing.limbing.record.internal.infra.VideoUploadTargetFactory.VideoUploadTarget;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.scheduler.RecordVideoDeletionScheduler;
import com.limbing.limbing.record.internal.event.rating.RatingPopulationChangedPublisher;
import com.limbing.limbing.record.internal.statistics.cache.StatisticsCacheEvictor;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] RECORD-001 (영상 기록 등록 - 1차 단계) 기록 생성 비즈니스 로직.
 *
 * 기록 생성(PENDING) + Presigned 업로드 URL 발급만 책임진다.
 * 업로드 확정 및 상태 전이는 {@link RecordConfirmService} 가 담당한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecordRegistrationService {

    /** 단건 등록은 시도 횟수를 받지 않는다. 배치 등록(RECORD-001)으로 일원화 중인 경로다. */
    private static final int SINGLE_UPLOAD_ATTEMPT_COUNT = 1;

    private final RecordRepository recordRepository;
    private final PresignedUrlGenerator presignedUrlGenerator;
    private final ResolveProblemApi resolveProblemApi;
    private final ProblemAttemptCountSynchronizer problemAttemptCountSynchronizer;
    private final VideoUploadTargetFactory videoUploadTargetFactory;
    private final RecordVideoDeletionScheduler recordVideoDeletionScheduler;
    private final RecordPublicationEventPublisher recordPublicationEventPublisher;
    private final StatisticsCacheEvictor statisticsCacheEvictor;
    private final RatingPopulationChangedPublisher ratingPopulationChangedPublisher;
    private final ClimbDateValidator climbDateValidator;

    @Transactional
    public UploadUrlResponse createPendingRecordWithUploadUrl(Long userId, UploadUrlRequest request) {
        climbDateValidator.validateNotFuture(userId, request.climbDate(), Instant.now());

        VideoUploadTarget uploadTarget = videoUploadTargetFactory.create(request.fileExtension());

        ProblemResolution resolution = resolveProblemApi.resolve(userId,
                request.sectorId(), request.gymDifficultyId(), request.gymHoldColorId(), request.climbDate());
        // 암장은 홀드 색이 결정한다. 요청의 gymId 와 어긋나면 다른 암장의 분류를 보낸 것이다.
        if (!resolution.gymId().equals(request.gymId())) {
            throw new RecordBusinessException(RecordErrorType.RECORD_GYM_MISMATCH);
        }
        RecordClassification classification = new RecordClassification(
                resolution.gymId(), request.sectorId(), request.gymDifficultyId(),
                request.gymHoldColorId(), resolution.problemId(), resolution.outdated());

        Record record = recordRepository.save(
                Record.createPending(userId, classification, WorkoutSessionPlacement.none(), request.climbResult(),
                        request.climbDate(), request.content(), SINGLE_UPLOAD_ATTEMPT_COUNT,
                        uploadTarget.objectKey())
        );

        PresignedUpload upload = presignedUrlGenerator.presignPut(uploadTarget.objectKey(),
                uploadTarget.contentType());

        return new UploadUrlResponse(
                record.getId(),
                upload.url(),
                uploadTarget.objectKey(),
                upload.expiresInSeconds()
        );
    }

}
