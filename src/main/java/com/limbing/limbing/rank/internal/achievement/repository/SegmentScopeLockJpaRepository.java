package com.limbing.limbing.rank.internal.achievement.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SegmentScopeLockJpaRepository extends JpaRepository<SegmentScopeLockJpaEntity, SegmentScopeKey> {

    /**
     * 스코프들을 {@link SegmentScopeKey} 정렬 순서대로 하나씩 보장하고 잠근다. 평가 트랜잭션의 첫 문장이어야 한다.
     *
     * <p>한 문장 {@code WHERE (...) IN (...) FOR UPDATE} 로 묶지 않는다. 잠금 획득 순서는 ORDER BY 가 아니라 실행 계획의
     * 스캔 순서를 따르므로, 두 평가가 겹치는 스코프를 서로 다른 순서로 잡아 교착할 수 있다. 행 단위로 고정 순서를 지킨다.
     */
    default void lockScopes(Collection<SegmentScopeKey> scopes) {
        List<SegmentScopeKey> ordered = scopes.stream().distinct().sorted().toList();
        for (SegmentScopeKey scope : ordered) {
            ensureScope(scope.getGymId(), scope.getBoard(), scope.getPeriodType(), scope.getPeriodKey(),
                    scope.getDifficultyKey());
            lockScope(scope.getGymId(), scope.getBoard(), scope.getPeriodType(), scope.getPeriodKey(),
                    scope.getDifficultyKey());
        }
    }

    /** {@code gym_id = gym_id} 는 값이 바뀌지 않는 no-op 이다. 삽입 여부는 쓰지 않으므로 카운터를 두지 않는다. */
    @Modifying
    @Query(value = """
            INSERT INTO rank_segment_scope_locks (gym_id, board, period_type, period_key, difficulty_key)
            VALUES (:gymId, :board, :periodType, :periodKey, :difficultyKey)
            ON DUPLICATE KEY UPDATE gym_id = gym_id
            """, nativeQuery = true)
    void ensureScope(@Param("gymId") Long gymId,
            @Param("board") String board,
            @Param("periodType") String periodType,
            @Param("periodKey") String periodKey,
            @Param("difficultyKey") Long difficultyKey);

    @Query(value = """
            SELECT gym_id FROM rank_segment_scope_locks
            WHERE gym_id = :gymId AND board = :board AND period_type = :periodType
              AND period_key = :periodKey AND difficulty_key = :difficultyKey
            FOR UPDATE
            """, nativeQuery = true)
    Optional<Long> lockScope(@Param("gymId") Long gymId,
            @Param("board") String board,
            @Param("periodType") String periodType,
            @Param("periodKey") String periodKey,
            @Param("difficultyKey") Long difficultyKey);

    /** 정리 스케줄러용. 같은 {@code period_type} 안에서 {@code period_key} 는 문자열 순서가 시간 순서다. */
    @Modifying
    @Query(value = """
            DELETE FROM rank_segment_scope_locks
            WHERE period_type = :periodType AND period_key < :periodKeyExclusive
            """, nativeQuery = true)
    int deleteExpired(@Param("periodType") String periodType,
            @Param("periodKeyExclusive") String periodKeyExclusive);
}
