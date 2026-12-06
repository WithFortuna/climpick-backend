package com.limbing.limbing.record.internal.domain;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.jspecify.annotations.Nullable;

import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;

/**
 * [INTERNAL] 한 번의 운동에서 올린 기록들을 묶는 단위.
 *
 * <p>운동 시간(started/ended/duration)은 선택이다. 타이머를 쓰지 않아도 기록은 등록되며
 * 이때 운동 시간만 집계되지 않는다.
 *
 * <p>{@code idempotencyKey} 의 중복 방지는 DB 유니크 제약이 보장한다. 애플리케이션 선조회는
 * 동시 요청에서 레이스가 나고, 중복 세션은 기록뿐 아니라 문제별 시도 횟수까지 영구 오염시킨다.
 */
@Entity
@Table(
        name = "workout_sessions",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_workout_sessions_user_idempotency_key",
                columnNames = {"user_id", "idempotency_key"}
        ),
        indexes = @Index(
                name = "idx_workout_sessions_user_climb_date",
                columnList = "user_id, climb_date, workout_session_id"
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkoutSession {

    public static final String IDEMPOTENCY_UNIQUE_KEY = "uq_workout_sessions_user_idempotency_key";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "workout_session_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "idempotency_key", length = 36, nullable = false)
    private String idempotencyKey;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "climb_date", nullable = false)
    private LocalDate climbDate;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    /** 실제 운동 시간. 일시정지·최소화가 있어 시작~종료 차이와 다를 수 있으므로 클라이언트가 따로 전달한다. */
    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    /**
     * 세션 수정의 낙관적 잠금 토큰. 수정 경로는 {@code OPTIMISTIC_FORCE_INCREMENT} 로 읽어 기록만 바뀌어도
     * 세션 버전을 올린다 — 같은 세션을 겹쳐 고친 두 트랜잭션 중 뒤에 커밋하는 쪽이
     * {@code UPDATE ... WHERE version = ?} 0건으로 실패한다. 트랜잭션 동안 쥐는 행 락은 없다.
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /**
     * 소프트 삭제 시각. 기록이 소프트 삭제라 세션 행을 물리 삭제할 수 없다 — 삭제된 기록도 FK 로 세션을 가리키고,
     * clientRecordId 유니크와 영상 파기 예약이 그 행을 전제로 한다. 삭제된 세션은 조회·수정 어디서도 없는 것(404)으로 본다.
     */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    private WorkoutSession(Long userId, String idempotencyKey, Long gymId, LocalDate climbDate,
            @Nullable Instant startedAt, @Nullable Instant endedAt, @Nullable Integer durationSeconds) {
        this.userId = userId;
        this.idempotencyKey = idempotencyKey;
        this.gymId = gymId;
        this.climbDate = climbDate;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.durationSeconds = durationSeconds;
    }

    public static WorkoutSession create(Long userId, String idempotencyKey, Long gymId, LocalDate climbDate,
            @Nullable Instant startedAt, @Nullable Instant endedAt, @Nullable Integer durationSeconds) {
        return new WorkoutSession(userId, idempotencyKey, gymId, climbDate, startedAt, endedAt, durationSeconds);
    }

    public boolean isOwnedBy(Long userId) {
        return this.userId.equals(userId);
    }

    /**
     * 세션 수정(PUT). 암장은 바꾸지 않는다 — 기록의 분류가 전부 그 암장 것이라 암장이 바뀌면
     * 모든 기록을 다시 골라야 하므로 새 세션으로 등록하는 편이 맞다.
     */
    public void update(LocalDate climbDate, @Nullable Instant startedAt, @Nullable Instant endedAt,
            @Nullable Integer durationSeconds) {
        this.climbDate = climbDate;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.durationSeconds = durationSeconds;
    }

    public boolean isOnClimbDate(LocalDate climbDate) {
        return this.climbDate.equals(climbDate);
    }

    public boolean isDeleted() {
        return this.deletedAt != null;
    }

    /** 기록이 전부 지워진 뒤에 부른다 — 살아 있는 기록을 남긴 채 세션만 지우면 그 기록은 어느 화면에도 안 나온다. */
    public void delete(Instant deletedAt) {
        if (isDeleted()) {
            throw new RecordBusinessException(RecordErrorType.WORKOUT_SESSION_NOT_FOUND);
        }
        this.deletedAt = deletedAt;
    }
}
