package com.limbing.limbing.record.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.GymApi;
import com.limbing.limbing.gym.ProblemResolution;
import com.limbing.limbing.gym.ProposeSchemeItemApi;
import com.limbing.limbing.gym.ResolveProblemApi;
import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordClassification;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.domain.WorkoutSession;
import com.limbing.limbing.record.internal.domain.WorkoutSessionPlacement;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateRequest;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateRequest.RecordItem;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateResponse;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateResponse.RecordItemResponse;
import com.limbing.limbing.record.internal.dto.RecordBatchCreateResponse.UploadTargetResponse;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;
import com.limbing.limbing.record.internal.infra.PresignedUrlGenerator;
import com.limbing.limbing.record.internal.infra.PresignedUrlGenerator.PresignedUpload;
import com.limbing.limbing.record.internal.infra.VideoUploadTargetFactory;
import com.limbing.limbing.record.internal.infra.VideoUploadTargetFactory.VideoUploadTarget;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.repository.WorkoutSessionRepository;
import com.limbing.limbing.record.internal.statistics.cache.StatisticsCacheEvictor;
import com.limbing.limbing.record.internal.service.ProblemAttemptCountSynchronizer.RecordSnapShot;
import com.limbing.limbing.common.exception.mysql.MySQLConstraintViolations;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] RECORD-001 운동 세션 단위 기록 일괄 등록.
 *
 * <p>[멱등] 멱등키는 응답 캐시가 아니라 "세션을 한 번만 만든다"는 보장이다. Presigned URL 은 600초면
 * 만료되므로 최초 응답을 그대로 리플레이하면 죽은 URL 을 주게 된다. 재요청에는 저장된 기록을 읽어
 * 응답을 다시 조립하고 URL 만 새로 서명한다.
 *
 * <p>Presigned URL 생성은 로컬 서명 연산이라 네트워크 I/O 가 없다. 트랜잭션 안에서 발급해
 * 실패 시 기록까지 함께 롤백되게 한다 — URL 없는 PENDING 기록이 남지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecordBatchCreateService {

    private static final int MAX_VIDEO_PER_BATCH = 10;

    private final WorkoutSessionRepository workoutSessionRepository;
    private final RecordRepository recordRepository;
    private final ResolveProblemApi resolveProblemApi;
    private final ProposeSchemeItemApi proposeSchemeItemApi;
    private final ProblemAttemptCountSynchronizer problemAttemptCountSynchronizer;
    private final VideoUploadTargetFactory videoUploadTargetFactory;
    private final PresignedUrlGenerator presignedUrlGenerator;
    private final GymApi gymApi;
    private final StatisticsCacheEvictor statisticsCacheEvictor;
    private final ClimbDateValidator climbDateValidator;

    @Transactional
    public RecordBatchCreateResponse createBatch(Long userId, RecordBatchCreateRequest request) {
        validateVideoCount(request.records());
        validateClientRecordIdsUnique(request.records());
        validateGymIsActive(request);
        climbDateValidator.validateNotFuture(userId, request.climbDate(), Instant.now());

        return workoutSessionRepository.findByUserIdAndIdempotencyKey(userId, request.idempotencyKey())
                .map(this::rebuildResponse)
                .orElseGet(() -> createSessionWithRecords(userId, request));
    }

    private void validateGymIsActive(RecordBatchCreateRequest request) {
        if (!gymApi.isGymActive(request.gymId())) {
            throw new RecordBusinessException(RecordErrorType.GYM_NOT_USABLE);
        }
    }

    private void validateVideoCount(List<RecordItem> items) {
        long numberOfVideos = items.stream().filter(RecordItem::hasVideo).count();
        if (numberOfVideos > MAX_VIDEO_PER_BATCH) {
            throw new RecordBusinessException(RecordErrorType.RECORD_BATCH_TOO_MANY_RECORDS);
        }
    }

    private void validateClientRecordIdsUnique(List<RecordItem> items) {
        Set<String> seen = new HashSet<>();
        for (RecordItem item : items) {
            if (!seen.add(item.clientRecordId())) {
                throw new RecordBusinessException(RecordErrorType.RECORD_BATCH_DUPLICATE_CLIENT_RECORD_ID);
            }
        }
    }

    /**
     * 세션과 기록을 함께 만드는 유일한 경로라 통계 무효화도 여기서 한 번이면 된다 —
     * 영상 없는 기록은 곧바로 COMPLETED 라 모집단에 들어가고, {@code workoutMinutes} 의 출처인
     * 세션도 같은 트랜잭션에서 생긴다. 멱등 재요청({@code rebuildResponse})은 바꾸는 것이 없어 제외한다.
     */
    private RecordBatchCreateResponse createSessionWithRecords(Long userId, RecordBatchCreateRequest request) {
        WorkoutSession session = saveSession(userId, request);
        List<RecordItemResponse> items = saveRecords(userId, request, session);

        statisticsCacheEvictor.evict(userId);
        return new RecordBatchCreateResponse(session.getId(), items);
    }

    private List<RecordItemResponse> saveRecords(Long userId, RecordBatchCreateRequest request,
        WorkoutSession session) {
        return request.records().stream()
            .sorted(Comparator.comparing(RecordItem::displayOrder))
            .map(item -> createRecord(userId, session.getId(), item, request.climbDate(), request.gymId()))
            .toList();
    }

    /**
     * 멱등 보장은 DB 유니크 제약이 맡는다. 애플리케이션 선조회만으로는 동시 요청에서 레이스가 나고,
     * 중복 배치는 기록뿐 아니라 문제별 누적 시도 횟수까지 영구 오염시킨다.
     */
    private WorkoutSession saveSession(Long userId, RecordBatchCreateRequest request) {
        try {
            return workoutSessionRepository.saveAndFlush(WorkoutSession.create(
                userId, request.idempotencyKey(), request.gymId(), request.climbDate(),
                request.sessionStartedAt(), request.sessionEndedAt(), request.durationSeconds()));
        } catch (DataIntegrityViolationException e) {
            if (MySQLConstraintViolations.isDuplicateErrorFor(
                e.getMostSpecificCause(),
                WorkoutSession.IDEMPOTENCY_UNIQUE_KEY)) {
                // 같은 멱등키의 최초 요청이 아직 커밋 전이라 조회에는 안 잡히고 유니크 제약에만 걸린다.
                throw new RecordBusinessException(RecordErrorType.RECORD_BATCH_IN_PROGRESS, e);
            }
            // 멱등키와 무관한 제약 위반(예: 존재하지 않는 암장 참조)은 멱등 충돌이 아니므로 그대로 올린다.
            throw e;
        }
    }

    private RecordItemResponse createRecord(
        Long userId,
        Long workoutSessionId,
        RecordItem item,
        LocalDate climbDate,
        Long gymId
    ) {
        RecordClassification classification = resolveClassification(userId, item, climbDate, gymId);
        WorkoutSessionPlacement placement = WorkoutSessionPlacement.of(
            workoutSessionId, item.clientRecordId(), item.displayOrder());

        if (!item.hasVideo()) {
            Record record = saveRecord(Record.createWithoutVideo(userId, classification, placement,
                item.climbResult(), climbDate, item.content(), item.attemptCount()));
            return new RecordItemResponse(item.clientRecordId(), record.getId(), record.getStatus(), null);
        }

        VideoUploadTarget uploadTarget = videoUploadTargetFactory.create(item.video().fileExtension());
        Record record = saveRecord(Record.createPending(userId, classification, placement, item.climbResult(),
            climbDate, item.content(), item.attemptCount(), uploadTarget.objectKey()));

        return new RecordItemResponse(
            item.clientRecordId(),
            record.getId(),
            record.getStatus(),
            presign(uploadTarget.objectKey(), uploadTarget.contentType())
        );
    }

    /**
     * 시도 횟수는 기록이 확정될 때 더해진다. 영상 있는 기록은 후처리 완료 시점이고, 영상 없는 기록은
     * 곧바로 확정되므로 여기서 바로 반영된다.
     */
    private Record saveRecord(Record record) {
        Record saved = recordRepository.save(record);
        problemAttemptCountSynchronizer.syncIfChanged(RecordSnapShot.NONE, saved);
        return saved;
    }

	/**
	 * 새 제안이면 먼저 검수 대기 행으로 실체화해 id 를 얻는다. 실체화는 이 트랜잭션에 참여하므로
	 * 아래 암장 불일치로 롤백되면 그 행도 함께 사라진다 — 고아 검수 대기 행이 남지 않는다.
	 */
    private RecordClassification resolveClassification(Long userId, RecordItem item, LocalDate climbDate,
            Long gymId) {
		Long gymDifficultyId = item.gymDifficultyId() != null
			? item.gymDifficultyId()
			: proposeSchemeItemApi.materializeDifficulty(item.newDifficulty().toProposal());
		Long gymHoldColorId = item.gymHoldColorId() != null
			? item.gymHoldColorId()
			: proposeSchemeItemApi.materializeHoldColor(item.newHoldColor().toProposal());

		ProblemResolution resolution = resolveProblemApi.resolve(
			userId, item.sectorId(), gymDifficultyId, gymHoldColorId, climbDate);

        // 암장은 홀드 색이 결정한다. 요청의 gymId 와 어긋나면 클라이언트가 다른 암장의 분류를 섞어 보낸 것이다.
        if (!resolution.gymId().equals(gymId)) {
            throw new RecordBusinessException(RecordErrorType.RECORD_GYM_MISMATCH);
        }
        return new RecordClassification(resolution.gymId(), item.sectorId(), gymDifficultyId,
                gymHoldColorId, resolution.problemId(), resolution.outdated());
    }

    private RecordBatchCreateResponse rebuildResponse(WorkoutSession session) {
        List<RecordItemResponse> items = recordRepository
                .findByWorkoutSessionIdOrderByDisplayOrderAsc(session.getId()).stream()
                .map(record -> new RecordItemResponse(record.getClientRecordId(), record.getId(),
                        record.getStatus(), reissuedUploadTarget(record)))
                .toList();
        return new RecordBatchCreateResponse(session.getId(), items);
    }

    /**
     * 저장해 둔 객체 키를 그대로 다시 서명한다. 새 키를 만들면 최초 시도에서 이미 올라간 바이트가 고아가 된다.
     *
     * <p>PENDING 이 아니면 발급하지 않는다 — PROCESSING·COMPLETED 는 업로드가 끝난 뒤라 후처리가 읽고 있는
     * 키에 쓰기 URL 을 내주게 되고, FAILED 는 영상 교체(RECORD-003) 가 복구 경로이기 때문이다.
     * 삭제된 기록(장기 PENDING 정리 포함)은 확정이 거절되므로 올릴 곳을 주지 않는다.
     */
    private UploadTargetResponse reissuedUploadTarget(Record record) {
        if (record.isDeleted() || record.getStatus() != RecordStatus.PENDING || !record.hasVideo()) {
            return null;
        }
        String objectKey = record.getObjectKey();
        return presign(objectKey, videoUploadTargetFactory.contentTypeOf(objectKey));
    }

    private UploadTargetResponse presign(String objectKey, String contentType) {
        PresignedUpload upload = presignedUrlGenerator.presignPut(objectKey, contentType);
        return new UploadTargetResponse(upload.url(), objectKey, contentType, upload.expiresInSeconds());
    }
}
