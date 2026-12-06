package com.limbing.limbing.record.internal.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.limbing.limbing.record.internal.domain.WorkoutSession;
import com.limbing.limbing.record.internal.dto.WorkoutMonthSessionCountRow;

import jakarta.persistence.LockModeType;

/**
 * [INTERNAL] Record 모듈 내부에서만 사용하는 운동 세션 리포지토리.
 *
 * <p>목록은 (등반일, ID) 내림차순 고정 정렬이다. 같은 날 여러 세션이 있으면 나중에 등록한 세션이 먼저다.
 */
public interface WorkoutSessionRepository extends JpaRepository<WorkoutSession, Long> {

    /** 멱등 재요청의 리플레이용. 삭제된 세션도 같은 키의 재전송에는 최초 응답을 돌려줘야 하므로 거르지 않는다. */
    Optional<WorkoutSession> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    Optional<WorkoutSession> findByIdAndDeletedAtIsNull(Long id);

    /**
     * 세션 수정(PUT)·삭제(DELETE)용. 행 락 없이 커밋 시점에 {@code version} 을 검사·증가시킨다.
     *
     * <p>같은 세션을 겹쳐 고친 두 트랜잭션(두 기기의 PUT, PUT 과 세션의 기록을 고치는 다른 경로 — 기록 PATCH/DELETE,
     * 업로드 확정, 영상 교체, 후처리 결과 반영, 미확정 정리)은 둘 다 옛 스냅샷으로 판단하므로 행 락만으로는 못 막는다 —
     * 삭제 판단이 둘 다 서서 시도 횟수가 두 번 빠지고, 전 컬럼 UPDATE 가 상대의 변경을 옛 값으로 덮는다. 뒤에 커밋하는
     * 쪽을 {@code ObjectOptimisticLockingFailureException} 으로 통째로 롤백시킨다. HTTP 경로는 파사드 서비스가 409 로
     * 바꿔 클라이언트가 다시 읽고 보내게 하고, 후처리 결과 반영은 파사드가 그 자리에서 다시 시도한다.
     */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select s from WorkoutSession s where s.id = :id and s.deletedAt is null")
    Optional<WorkoutSession> findByIdForEdit(@Param("id") Long id);

    @Query("""
            select s from WorkoutSession s
            where s.userId = :userId and s.climbDate between :start and :end and s.deletedAt is null
            order by s.climbDate desc, s.id desc
            """)
    List<WorkoutSession> findInPeriod(@Param("userId") Long userId, @Param("start") LocalDate start,
            @Param("end") LocalDate end, Pageable pageable);

    /**
     * 등반일이 {@code upTo} 이하인 세션이 있는 달을 최신 달부터, 그 달 세션 수와 함께 조회한다.
     *
     * <p>달마다 {@code max(climb_date)} 를 찾아 내려가면 달 수만큼 왕복한다. 이 쿼리는 사용자의 {@code upTo} 이하
     * 세션을 인덱스로만 훑어 묶으므로 한 번에 끝나고, 사용자당 세션은 수백 건 수준이라 훑는 비용이 왕복보다 싸다.
     */
    @Query("""
            select year(s.climbDate) as climbYear, month(s.climbDate) as climbMonth, count(s) as sessionCount
            from WorkoutSession s
            where s.userId = :userId and s.climbDate <= :upTo and s.deletedAt is null
            group by year(s.climbDate), month(s.climbDate)
            order by year(s.climbDate) desc, month(s.climbDate) desc
            """)
    List<WorkoutMonthSessionCountRow> findMonthsWithSessionCountUpTo(@Param("userId") Long userId,
            @Param("upTo") LocalDate upTo, Pageable pageable);

    /** (climbDate, id) 보다 앞선(더 오래된) 세션을 최신순으로 조회한다. 상세의 직전 세션 조회에 쓴다. */
    @Query("""
            select s from WorkoutSession s
            where s.userId = :userId and s.deletedAt is null
              and (s.climbDate < :climbDate or (s.climbDate = :climbDate and s.id < :id))
            order by s.climbDate desc, s.id desc
            """)
    List<WorkoutSession> findOlderThan(@Param("userId") Long userId, @Param("climbDate") LocalDate climbDate,
            @Param("id") Long id, Pageable pageable);

    @Modifying
    @Query("delete from WorkoutSession s where s.userId = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
