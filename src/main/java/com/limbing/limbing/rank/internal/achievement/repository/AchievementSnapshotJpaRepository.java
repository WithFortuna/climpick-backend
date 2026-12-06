package com.limbing.limbing.rank.internal.achievement.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AchievementSnapshotJpaRepository extends JpaRepository<AchievementSnapshotJpaEntity, Long> {

    /**
     * 행이 없으면 빈 스냅샷으로 만든다. 평가 트랜잭션의 첫 문장이어야 한다 — 행이 없는 신규 사용자의 동시 평가 둘이
     * 모두 "행 없음"을 읽고 각자 알림을 내지 않도록, 잠글 행을 먼저 보장한다(convention §9).
     *
     * <p>{@code user_id = user_id} 는 값이 바뀌지 않는 no-op 이다. 삽입 여부는 쓰지 않으므로 카운터를 두지 않는다.
     */
    @Modifying
    @Query(value = """
            INSERT INTO rank_achievement_snapshots (user_id)
            VALUES (:userId)
            ON DUPLICATE KEY UPDATE user_id = user_id
            """, nativeQuery = true)
    int ensureRow(@Param("userId") Long userId);

    /** {@link #ensureRow} 뒤에 부른다. 반환 엔티티는 영속 상태라 고친 값이 커밋 때 반영된다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM AchievementSnapshotJpaEntity s WHERE s.userId = :userId")
    Optional<AchievementSnapshotJpaEntity> findForUpdate(@Param("userId") Long userId);

    /** 행을 보장한 뒤 잠근다. 같은 사용자의 평가·연출 seen 이 이 잠금으로 직렬화된다. */
    default AchievementSnapshotJpaEntity ensureAndLock(Long userId) {
        ensureRow(userId);
        return findForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("achievement snapshot row missing: userId=" + userId));
    }
}
