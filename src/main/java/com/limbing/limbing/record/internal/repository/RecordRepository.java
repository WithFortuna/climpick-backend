package com.limbing.limbing.record.internal.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.limbing.limbing.record.internal.domain.ClimbResult;
import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.dto.GymVisitRow;
import com.limbing.limbing.record.internal.dto.MemberVideoRow;
import com.limbing.limbing.record.internal.dto.UserCompletedCountRow;
import com.limbing.limbing.record.internal.dto.WorkoutClimbDateCountRow;

import jakarta.persistence.LockModeType;

/**
 * [INTERNAL] Record 모듈 내부에서만 사용하는 리포지토리.
 */
public interface RecordRepository extends JpaRepository<Record, Long> {

    List<Record> findByUserId(Long userId);

    List<Record> findAllByIdInAndDeletedAtIsNull(Collection<Long> recordIds);

    /**
     * 공개 조건은 {@code Record.isPublished()} 와 같다. 인덱스: {@code idx_record_user_climb_date} 의
     * {@code user_id} 선두로 한 사용자의 기록만 훑고 {@code created_at} 은 행 필터로 건다.
     * 같은 초 업로드가 흔해 id 로 순서를 확정한다.
     */
    @Query("""
            select r from Record r
            where r.userId = :userId and r.status = :status and r.s3VideoInfo.url is not null
              and r.deletedAt is null and r.createdAt >= :from and r.createdAt < :to
            order by r.createdAt desc, r.id desc
            """)
    List<Record> findPublishedByUserIdAndCreatedAtBetween(@Param("userId") Long userId,
            @Param("status") RecordStatus status, @Param("from") Instant from, @Param("to") Instant to);

    /**
     * 인덱스: {@code created_at} 인덱스가 없어 {@code records} 풀스캔이다. 호출자가 주 1회 배치뿐이라 수용하며,
     * 기록 규모가 커지면 {@code idx_record_created_at} 마이그레이션을 별도로 추가한다.
     */
    @Query("""
            select distinct r.userId from Record r
            where r.status = :status and r.s3VideoInfo.url is not null
              and r.deletedAt is null and r.createdAt >= :from and r.createdAt < :to
            """)
    List<Long> findUserIdsWithPublishedCreatedAtBetween(@Param("status") RecordStatus status,
            @Param("from") Instant from, @Param("to") Instant to);

    /** 장기 PENDING 정리 배치 대상. 건별 트랜잭션에서 잠가 다시 읽으므로 id 만 가져온다. */
    @Query("""
            select r.id from Record r
            where r.status = :status and r.pendingSince <= :threshold and r.deletedAt is null
            order by r.pendingSince asc
            """)
    List<Long> findStalePendingRecordIds(
            @Param("status") RecordStatus status,
            @Param("threshold") Instant threshold,
            Pageable pageable);

    /** 구버전 인스턴스가 만든 PENDING 행은 진입 시각이 비어 정리 대상에 오르지 못한다. 발견 시점으로 채운다. */
    @Modifying
    @Query("update Record r set r.pendingSince = :now where r.status = :status and r.pendingSince is null")
    int fillMissingPendingSince(@Param("status") RecordStatus status, @Param("now") Instant now);

    /**
     * 업로드 확정(confirm)이 상태를 전이하기 전에 행을 잠근다. {@code Record} 에 낙관적 잠금이 없어,
     * 응답 유실 뒤 재시도가 첫 요청의 커밋 전에 도착하면 둘 다 PENDING 을 읽고 outbox 를 각각 적재해
     * 같은 영상의 후처리가 두 번 돈다. 잠그면 뒤 요청은 앞 요청의 커밋 뒤 PROCESSING 을 읽어 멱등 분기로 빠진다.
     * 메서드 이름만으로는 파생 쿼리가 만들어지지 않으므로(Spring Data 가 {@code idForUpdate} 속성을 찾는다) JPQL 을 명시한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Record r where r.id = :id")
    Optional<Record> findByIdForUpdate(@Param("id") Long id);

    /** 체계 항목 정정 시 옮겨야 할 기록. 삭제된 기록도 통계 재집계 대상이라 상태로 거르지 않는다. */
    List<Record> findByGymDifficultyId(Long gymDifficultyId);

    List<Record> findByGymHoldColorId(Long gymHoldColorId);

    /** 멱등 재요청에서 최초 생성분을 요청 순서 그대로 되돌려주기 위해 표시 순서로 정렬한다. */
    List<Record> findByWorkoutSessionIdOrderByDisplayOrderAsc(Long workoutSessionId);

    /** 세션 목록·상세용. 삭제된 기록은 뺀다 — 삭제는 "없던 일"이라 완등 수에도 들어가지 않는다. */
    List<Record> findByWorkoutSessionIdInAndDeletedAtIsNull(Collection<Long> workoutSessionIds);

    /**
     * 기록 삭제 뒤 세션이 비는지 판정한다. 지우는 기록을 ID 로 제외하므로 그 기록의 소프트 삭제가 아직 flush 되지
     * 않았어도 답이 같다.
     */
    boolean existsByWorkoutSessionIdAndIdNotAndDeletedAtIsNull(Long workoutSessionId, Long id);

    /**
     * 세션 등반일별 완등 수. 세션 목록의 완등 수와 같은 모집단(삭제되지 않은 기록, 영상 상태 무관)이다.
     *
     * <p>기록의 등반일이 아니라 세션을 거쳐 센다 — 세션 없는 기록(구버전)은 어느 세션 항목에도 안 나오므로
     * 그것까지 세면 월 합계가 항목 합보다 커진다.
     */
    @Query("""
            select s.climbDate as climbDate, count(r) as count
            from Record r join WorkoutSession s on r.workoutSessionId = s.id
            where s.userId = :userId and s.climbDate between :start and :end
              and r.deletedAt is null and r.climbResult = :climbResult
            group by s.climbDate
            """)
    List<WorkoutClimbDateCountRow> countBySessionClimbDateInPeriod(@Param("userId") Long userId,
            @Param("start") LocalDate start, @Param("end") LocalDate end,
            @Param("climbResult") ClimbResult climbResult);

    /**
     * 문제 OUTDATED 전파. 이미 outdated 인 기록은 건드리지 않아 재발행된 이벤트에도 멱등하다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Record r set r.outdated = true "
            + "where r.problemId in :problemIds and r.outdated = false")
    int markOutdatedByProblemIds(@Param("problemIds") Collection<Long> problemIds);

    /**
     * 위 전파가 건드릴 기록의 소유자들. 벌크 update 는 누가 영향받았는지 돌려주지 않는데
     * {@code outdated} 는 미션 통계에 들어가므로 전파 전에 미리 뽑아 캐시를 버릴 대상을 정한다.
     * 조건이 update 와 같아 {@code idx_record_problem_outdated} 를 그대로 탄다.
     */
    @Query("select distinct r.userId from Record r "
            + "where r.problemId in :problemIds and r.outdated = false")
    List<Long> findUserIdsToMarkOutdated(@Param("problemIds") Collection<Long> problemIds);

    /**
     * 홀드 교체일 이후 등반된, 문제에 귀속된 기록들을 조회한다 — 이들은 새 세대 문제로 재귀속되어야 한다.
     * 교체일 당일(climbDate == changedAt)은 이전 세대이므로 strict {@code >} 로 제외한다.
     */
    @Query("select r from Record r "
            + "where r.sectorId = :sectorId and r.climbDate > :changedAt "
            + "and r.problemId is not null and r.deletedAt is null")
    List<Record> findAttachedBySectorClimbedAfter(
            @Param("sectorId") Long sectorId, @Param("changedAt") LocalDate changedAt);

    /**
     * userIds 의 특정 등반일 완등 기록 수 (크루 인증 요약 통계용).
     * userIds 가 비어 있으면 호출하지 말 것.
     */
    @Query("select count(r) from Record r "
            + "where r.userId in :userIds and r.climbDate = :climbDate "
            + "and r.status = :status and r.climbResult = :climbResult "
            + "and r.deletedAt is null")
    long countByUserIdsAndClimbDate(
            @Param("userIds") Collection<Long> userIds,
            @Param("climbDate") LocalDate climbDate,
            @Param("status") RecordStatus status,
            @Param("climbResult") ClimbResult climbResult);

    /**
     * 유저별 기간 내(양끝 포함) 완등 수와 최근 완등 시각 (크루 주간 리포트용).
     * userIds 가 비어 있으면 호출하지 말 것.
     */
    @Query("select r.userId as userId, count(r) as completedCount, max(r.createdAt) as lastCompletedAt "
            + "from Record r "
            + "where r.userId in :userIds and r.climbDate between :startDate and :endDate "
            + "and r.status = :status and r.climbResult = :climbResult "
            + "and r.deletedAt is null "
            + "group by r.userId")
    List<UserCompletedCountRow> countCompletedByUserIdsInPeriod(
            @Param("userIds") Collection<Long> userIds,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("status") RecordStatus status,
            @Param("climbResult") ClimbResult climbResult);

    /**
     * 기간 내(양끝 포함) 고유 (유저, 암장, 등반일) 방문 조합 (크루 주간 리포트용) — 완등 여부 무관.
     * userIds 가 비어 있으면 호출하지 말 것.
     */
    @Query("select distinct r.userId as userId, r.gymId as gymId, r.climbDate as climbDate "
            + "from Record r "
            + "where r.userId in :userIds and r.climbDate between :startDate and :endDate "
            + "and r.status = :status "
            + "and r.deletedAt is null")
    List<GymVisitRow> findDistinctGymVisitsInPeriod(
            @Param("userIds") Collection<Long> userIds,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("status") RecordStatus status);

    /** 조회수를 원자적으로 1 증가시킨다. 읽고-쓰는 방식의 갱신 유실을 막기 위해 벌크 업데이트를 사용한다. */
    @Modifying
    @Query("update Record r set r.views = r.views + 1 where r.id = :recordId")
    int incrementViews(@Param("recordId") Long recordId);

    /**
     * 유저별 최신 공개(COMPLETED, 미삭제) 기록을 유저당 최대 perUserLimit 개씩 조회한다.
     * userIds 가 비어 있으면 호출하지 말 것.
     */
    @Query(value = """
            SELECT t.video_id      AS recordId,
                   t.user_id       AS userId,
                   t.gym_id        AS gymId,
                   t.url           AS videoUrl,
                   t.thumbnail_url AS thumbnailUrl,
                   t.climb_result  AS climbResult,
                   t.views         AS views,
                   t.created_at    AS createdAt
            FROM (
                SELECT r.*,
                       ROW_NUMBER() OVER (PARTITION BY r.user_id ORDER BY r.video_id DESC) AS rn
                FROM records r
                WHERE r.user_id IN (:userIds)
                  AND r.status = 'COMPLETED'
                  AND r.url IS NOT NULL
                  AND r.deleted_at IS NULL
            ) t
            WHERE t.rn <= :perUserLimit
            ORDER BY t.user_id ASC, t.video_id DESC
            """, nativeQuery = true)
    List<MemberVideoRow> findLatestRecordsPerUser(@Param("userIds") List<Long> userIds,
                                                  @Param("perUserLimit") int perUserLimit);

    @Modifying
    @Query("delete from Record r where r.userId = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
