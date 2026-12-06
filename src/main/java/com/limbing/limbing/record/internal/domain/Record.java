package com.limbing.limbing.record.internal.domain;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

/**
 * [INTERNAL] Record(기록/영상) 엔티티.
 *
 * <p>[모듈 경계] 다른 모듈(user, problem 등)의 엔티티를 직접 참조(@ManyToOne)하지 않고
 * 식별자만 보관한다. 분류(gym/sector/difficulty/holdColor)도 기록이 자체 보유하므로
 * 문제에 귀속되지 않은 기록도 분류로 검색된다.
 *
 * <p>[1차 등록 규칙]
 * <ul>
 *   <li>최초 상태는 {@link RecordStatus#PENDING}.</li>
 *   <li>{@code video_id} PK 는 DB AUTO_INCREMENT, 생성/수정 시각은 DB 기본값에 위임(미매핑).</li>
 * </ul>
 */
@Entity
@Table(
        name = "records",
        indexes = {
                @Index(name = "idx_record_problem_outdated", columnList = "problem_id, outdated"),
                // 통계 조회 전용. 기간 조회(BETWEEN)와 평생 조회(IS NOT NULL) 가 모두 이 조합으로 좁힌다.
                @Index(name = "idx_record_user_climb_date", columnList = "user_id, climb_date"),
                // 세그먼트 보드(RANK-005) 전용. 한 암장·기간의 기록을 사용자별로 모은다.
                @Index(name = "idx_record_gym_climb_date_user", columnList = "gym_id, climb_date, user_id"),
                // 장기 PENDING 정리 배치 전용.
                @Index(name = "idx_record_status_pending_since", columnList = "status, pending_since")
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uq_records_session_client_record_id",
                columnNames = {"workout_session_id", "client_record_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Record {

    public static final String SESSION_CLIENT_RECORD_UNIQUE_KEY = "uq_records_session_client_record_id";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "video_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** null = 세션 없이 등록된 기록. 이 경우 운동 시간만 집계되지 않는다. */
    @Column(name = "workout_session_id")
    private Long workoutSessionId;

    /** 배치 응답의 매칭 키. 세션 안에서 유일하다. */
    @Column(name = "client_record_id", length = 36)
    private String clientRecordId;

    @Column(name = "display_order")
    private Integer displayOrder;

    /** canonical 문제 링크. null = 분류가 부족해 아직 특정 루트로 귀속 불가. */
    @Column(name = "problem_id")
    private Long problemId;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "sector_id")
    private Long sectorId;

    @Column(name = "gym_difficulty_id")
    private Long gymDifficultyId;

    @Column(name = "gym_hold_color_id", nullable = false)
    private Long gymHoldColorId;

    /**
     * 1차 등록 시 업로드 대상 S3 객체 키를 저장한다
     */
    @Embedded
    private S3VideoInfo s3VideoInfo;

    /** 1차 단계에서는 null. 2차(썸네일 추출)에서 채워진다. */
    @Column(name = "thumbnail_url", length = 2083)
    private String thumbnailUrl;

    @Column(name = "content", length = 500)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private RecordStatus status;

    /** PENDING 진입 시각. 영상 교체로 되돌아온 경우도 갱신되므로 장기 PENDING 판정은 created_at 이 아닌 이 값을 본다. */
    @Column(name = "pending_since")
    private Instant pendingSince;

    @Enumerated(EnumType.STRING)
    @Column(name = "climb_result", length = 20)
    private ClimbResult climbResult;

    @Column(name = "climb_date")
    private LocalDate climbDate;

    /** 그 문제를 완등하거나 포기하기까지 붙은 횟수. 플래시는 이 값이 1 이면서 완등인 경우로 파생 판정한다. */
    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "is_answer_key", nullable = false)
    private boolean answerKey;

    @Column(name = "views", nullable = false)
    private int views;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** RecordStatus(후처리 파이프라인)와 직교하는 별도 축. 홀드 교체 캐스케이드가 개별 기록에 표시한다. */
    @Column(name = "outdated", nullable = false)
    private boolean outdated;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    private Record(Long userId, RecordClassification classification, WorkoutSessionPlacement placement,
            ClimbResult climbResult, LocalDate climbDate, String content, int attemptCount,
            RecordStatus status, String objectKey) {
        this.userId = userId;
        applyClassification(classification);
        applyWorkoutSessionPlacement(placement);
        this.climbResult = climbResult;
        this.climbDate = climbDate;
        this.content = content;
        this.attemptCount = attemptCount;
        this.status = status;
        this.pendingSince = status == RecordStatus.PENDING ? Instant.now() : null;
        // 영상 없는 기록은 임베디드 값 자체를 비운다. 컬럼이 전부 NULL 이면 재조회 때도 null 로 돌아오므로
        // 빈 인스턴스를 두면 같은 기록이 트랜잭션 안팎에서 다르게 보인다.
        this.s3VideoInfo = objectKey == null ? null : S3VideoInfo.objectKey(objectKey);
        this.thumbnailUrl = null;
        this.answerKey = false;
        this.views = 0;
    }

    /**
     * 1차 등록용 팩토리. PENDING 상태의 기록을 생성하고 업로드 대상 객체 키를 보관한다.
     */
    public static Record createPending(Long userId, RecordClassification classification,
            WorkoutSessionPlacement placement, ClimbResult climbResult, LocalDate climbDate, String content,
            int attemptCount, String objectKey) {
        return new Record(userId, classification, placement, climbResult, climbDate, content, attemptCount,
                RecordStatus.PENDING, objectKey);
    }

    /**
     * 영상 없이 등록된 기록. 후처리 파이프라인(PENDING → PROCESSING → COMPLETED)을 탈 것이 없으므로
     * 곧바로 COMPLETED 로 만든다. 다만 {@link #isPublished()} 는 영상을 요구하므로 피드·검색과
     * 프로필 영상 목록에는 노출되지 않고, 캘린더·통계에만 반영된다.
     */
    public static Record createWithoutVideo(Long userId, RecordClassification classification,
            WorkoutSessionPlacement placement, ClimbResult climbResult, LocalDate climbDate, String content,
            int attemptCount) {
        return new Record(userId, classification, placement, climbResult, climbDate, content, attemptCount,
                RecordStatus.COMPLETED, null);
    }

    /** 기록의 소유자(업로더)인지 확인한다. */
    public boolean isOwnedBy(Long userId) {
        return this.userId.equals(userId);
    }

    /**
     * 영상 외 메타데이터(분류/코멘트/등반 결과)를 부분 수정한다(RECORD PATCH).
     *
     * <p>[부분 수정 규칙] 각 인자는 {@code null} 이면 "변경 없음"으로 간주한다.
     * 따라서 {@code content} 를 빈 값으로 지우려면 {@code null} 이 아닌 빈 문자열("")을 넘겨야 한다.
     *
     * <p>[수정 가능 조건] 후처리가 끝나 공개 가능한 {@link RecordStatus#COMPLETED} 상태에서만 수정할 수 있다.
     */
    public void updateMetadata(RecordClassification classification, String content, ClimbResult climbResult,
            LocalDate climbDate, Integer attemptCount) {
        ensureEditable();
        if (classification != null) {
            applyClassification(classification);
        }
        if (content != null) {
            this.content = content;
        }
        if (climbResult != null) {
            this.climbResult = climbResult;
        }
        if (climbDate != null) {
            this.climbDate = climbDate;
        }
        if (attemptCount != null) {
            this.attemptCount = attemptCount;
        }
    }

    private void applyWorkoutSessionPlacement(WorkoutSessionPlacement placement) {
        this.workoutSessionId = placement.workoutSessionId();
        this.clientRecordId = placement.clientRecordId();
        this.displayOrder = placement.displayOrder();
    }

    /**
     * 문제에 링크되면 탈거 여부는 그 문제의 상태가 결정한다 — 이미 탈거된 세대의 문제에 뒤늦게 링크되는 기록도
     * 곧바로 탈거로 표시되어야 하고, 반대로 살아있는 문제로 재분류하면 표시가 풀려야 한다.
     * 미귀속(problemId == null) 기록의 탈거는 그 기록 자신에게 쌓인 제보로만 결정되는 독립 축이므로,
     * 분류 수정이 이를 되돌리지 않도록 기존 값을 보존한다.
     *
     * <p>[의도적 이월] 미귀속 기록이 자기 제보로 탈거된 뒤 완전분류로 재분류되면 탈거 표시는 문제 상태를 따라 풀리지만,
     * 그 기록에 쌓인 제보 행은 남아 새 문제의 임계치 합산에 포함된다. 제보는 기록에 달린 것이고 기록이 문제에
     * 귀속됐으니 따라간다는 해석이다.
     */
    private void applyClassification(RecordClassification classification) {
        this.gymId = classification.gymId();
        this.sectorId = classification.sectorId();
        this.gymDifficultyId = classification.gymDifficultyId();
        this.gymHoldColorId = classification.gymHoldColorId();
        this.problemId = classification.problemId();
        if (classification.problemId() != null) {
            this.outdated = classification.outdated();
        }
    }

    /**
     * 관리자 검수에서 분류 항목이 다른 항목으로 흡수됐을 때 참조를 옮긴다.
     *
     * <p>유저의 수정이 아니라 체계 정리의 결과이므로 {@link #ensureEditable()} 를 거치지 않는다 —
     * 후처리 중인 기록도 같이 옮겨가지 않으면 곧 사라질 항목을 계속 가리키게 된다.
     */
    public void reassignDifficulty(Long gymDifficultyId) {
        this.gymDifficultyId = gymDifficultyId;
    }

    /** {@link #reassignDifficulty(Long)} 의 홀드 색 축. */
    public void reassignHoldColor(Long gymHoldColorId) {
        this.gymHoldColorId = gymHoldColorId;
    }

    /** 메타데이터 수정이 허용되는 상태인지 확인한다. COMPLETED 가 아니면 수정 불가. */
    private void ensureEditable() {
        if (this.status != RecordStatus.COMPLETED) {
            throw new RecordBusinessException(RecordErrorType.RECORD_NOT_EDITABLE);
        }
    }

    public boolean isDeleted() {
        return this.deletedAt != null;
    }

    /**
     * 임베디드 값은 컬럼이 NULL 이면 하이버네이트가 인스턴스를 null 로 주지만, 그 판단은 매핑 설정에 달려 있다.
     * 어느 쪽으로 돌아와도 같게 답하도록 내부 값까지 확인한다.
     */
    public boolean hasVideo() {
        return this.s3VideoInfo != null && this.s3VideoInfo.getUrl() != null;
    }

    /**
     * 프로필의 "공개 영상 수"(USER-003 ⑭)에 집계되는 상태인지.
     * 현 단계는 모든 영상이 공개라고 전제하므로 후처리까지 끝난 미삭제 기록이 대상이다.
     *
     * <p>영상 없는 기록은 COMPLETED 로 생성되지만 공개 대상이 아니다(RECORD-001 ⑮) — 피드·검색에
     * 노출하지 않고 본인 기록 목록과 통계에만 반영한다.
     */
    public boolean isPublished() {
        return this.status == RecordStatus.COMPLETED && hasVideo() && !isDeleted();
    }

    /**
     * 문제별 누적 시도 횟수에 집계되는 상태인지.
     *
     * <p>등록만으로는 세지 않고 기록이 확정된 뒤에 센다 — 업로드·후처리 중이거나 최종 실패한 기록은
     * 아직(또는 더는) 집계 대상이 아니다. 영상 없는 기록은 후처리를 탈 것이 없어 곧바로 확정되므로
     * 포함되고, 공개 여부({@link #isPublished()})와 달리 영상 보유는 묻지 않는다.
     */
    public boolean countsAttempts() {
        return this.status == RecordStatus.COMPLETED && !isDeleted();
    }

    /**
     * 확정이 이미 반영된 상태인지(PROCESSING 또는 COMPLETED).
     * 응답 유실 뒤 재시도로 다시 온 confirm 을 성공으로 답하기 위한 판별이며, FAILED 는 영상 교체로
     * 복구해야 하므로 포함하지 않는다.
     */
    public boolean isAlreadyConfirmed() {
        return this.status == RecordStatus.PROCESSING || this.status == RecordStatus.COMPLETED;
    }

    /** 업로드 확정 없이 {@code threshold} 이전부터 PENDING 에 머문, 정리 대상 기록인지. */
    public boolean isStalePending(Instant threshold) {
        return this.status == RecordStatus.PENDING && !isDeleted()
                && this.pendingSince != null && !this.pendingSince.isAfter(threshold);
    }

    public void delete(Instant deletedAt) {
        if (isDeleted()) {
            throw new RecordBusinessException(RecordErrorType.RECORD_ALREADY_DELETED);
        }
        this.deletedAt = deletedAt;
    }

    /** 홀드 교체 캐스케이드가 problem_id 기준으로 벌크 호출하므로 멱등 처리한다. */
    public void markOutdated() {
        if (this.outdated) {
            return;
        }
        this.outdated = true;
    }

    /**
     * 홀드 교체로 교체일 이후 등반 기록이 새 세대 문제로 재귀속될 때 호출한다.
     * 분류(gym/sector/difficulty/holdColor)는 그대로이고 귀속 문제와 그 탈거 여부만 바뀐다.
     */
    public void relinkProblem(Long problemId, boolean outdated) {
        this.problemId = problemId;
        this.outdated = outdated;
    }

    /**
     * 영상 파일 교체(RECORD-003) 1차. 기존 2단계 업로드 흐름을 재활용하기 위해, 새 영상의 업로드 대상 객체 키를 연결하고
     * 기록을 재업로드 대기 상태(PENDING)로 되돌린다. 실제 PENDING → PROCESSING 전이와 후처리는 기존 확정(confirm) 흐름이 담당한다.
     *
     * <p>업로드 전(PENDING)에도 다시 발급할 수 있어야 업로드를 이탈한 기록이 복구된다. 후처리가 이전 키를 읽고 있는
     * PROCESSING 만 막는다.
     */
    public void replaceVideo(String newObjectKey) {
        if (isDeleted()) {
            throw new RecordBusinessException(RecordErrorType.RECORD_ALREADY_DELETED);
        }
        if (this.status == RecordStatus.PROCESSING) {
            throw new RecordBusinessException(RecordErrorType.RECORD_NOT_EDITABLE);
        }
        this.s3VideoInfo = S3VideoInfo.objectKey(newObjectKey);
        this.thumbnailUrl = null;
        this.status = RecordStatus.PENDING;
        this.pendingSince = Instant.now();
    }

    public String getVideoUrl() {
        return hasVideo() ? this.s3VideoInfo.getUrl() : null;
    }

    /**
     * 2차(업로드 확정) 단계에서 호출. 클라이언트가 S3 업로드를 마쳤다는 알림을 받아 후처리 대기 상태(PROCESSING)로 전이한다.
     *
     * <p>삭제된 기록은 status 가 PENDING 으로 남아 있어도 거절한다. 받아 주면 보이지 않는 기록에 후처리가 돌고,
     * 그 산출물(썸네일·트랜스코딩본)은 삭제 예약되지 않아 스토리지에 남는다.
     */
    public void startProcessing() {
        if (isDeleted()) {
            throw new RecordBusinessException(RecordErrorType.RECORD_ALREADY_DELETED);
        }
        if (this.status != RecordStatus.PENDING) {
            throw new RecordBusinessException(RecordErrorType.INVALID_RECORD_STATUS);
        }
        this.status = RecordStatus.PROCESSING;
    }

    /**
     * 4차(비동기 후처리) 성공 시 호출. 원본 영상 URL/썸네일 URL 을 확정하고 COMPLETED 로 전이한다.
     * PROCESSING 에서만 전이 가능하다.
     */
    public void markCompleted(String videoUrl, String thumbnailUrl) {
        if (this.status != RecordStatus.PROCESSING) {
            throw new RecordBusinessException(RecordErrorType.INVALID_RECORD_STATUS);
        }
        // PROCESSING 은 업로드 대상 객체 키를 가진 기록만 도달하므로 임베디드 값이 반드시 있다.
        this.s3VideoInfo.setVideoUrl(videoUrl);
        this.thumbnailUrl = thumbnailUrl;
        this.status = RecordStatus.COMPLETED;
    }

    /**
     * 4차(비동기 후처리) 실패 시 호출. FAILED 로 전이한다(어느 상태에서든 허용 — 멱등 처리).
     */
    public void markFailed() {
        this.status = RecordStatus.FAILED;
    }

    /** 현재 보관 중인 S3 객체 키(1차에서 저장). 후처리 단계에서 원본 다운로드 기준점으로 사용한다. */
    public String getObjectKey() {
        return getVideoUrl();
    }
}
