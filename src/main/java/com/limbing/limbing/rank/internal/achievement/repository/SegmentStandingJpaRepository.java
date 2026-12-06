package com.limbing.limbing.rank.internal.achievement.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SegmentStandingJpaRepository extends JpaRepository<SegmentStandingJpaEntity, SegmentStandingId> {

    /** 스코프에서 현재 플래그가 true 인 행. 밀려난 사용자를 false 로 내릴 때 전수 비교한다(동점 공동 3위). */
    default List<SegmentStandingJpaEntity> findTop3Holders(SegmentScopeKey scope) {
        return findTop3Holders(scope.getGymId(), scope.getBoard(), scope.getPeriodType(), scope.getPeriodKey(),
                scope.getDifficultyKey());
    }

    @Query("""
            SELECT s FROM SegmentStandingJpaEntity s
            WHERE s.gymId = :gymId AND s.board = :board AND s.periodType = :periodType
              AND s.periodKey = :periodKey AND s.difficultyKey = :difficultyKey AND s.inTop3 = true
            """)
    List<SegmentStandingJpaEntity> findTop3Holders(@Param("gymId") Long gymId,
            @Param("board") String board,
            @Param("periodType") String periodType,
            @Param("periodKey") String periodKey,
            @Param("difficultyKey") Long difficultyKey);

    /** 정리 스케줄러용. 같은 {@code period_type} 안에서 {@code period_key} 는 문자열 순서가 시간 순서다. */
    @Modifying
    @Query(value = """
            DELETE FROM rank_segment_standings
            WHERE period_type = :periodType AND period_key < :periodKeyExclusive
            """, nativeQuery = true)
    int deleteExpired(@Param("periodType") String periodType,
            @Param("periodKeyExclusive") String periodKeyExclusive);
}
