package com.limbing.limbing.rank.internal.achievement.repository;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [INTERNAL] 세그먼트 스코프 잠금 행(rank_segment_scope_locks). 같은 스코프의 TOP3 평가를 직렬화한다.
 *
 * <p>standings 행은 첫 진입 전에는 없으므로 잠금 대상이 될 수 없다. 그래서 스코프마다 잠금 전용 행을 둔다.
 * 행은 {@link SegmentScopeLockJpaRepository#lockScopes} 가 만들고 잠근다.
 */
@Entity
@Table(name = "rank_segment_scope_locks")
@IdClass(SegmentScopeKey.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SegmentScopeLockJpaEntity {

    @Id
    @Column(name = "gym_id")
    private Long gymId;

    @Id
    @Column(name = "board", length = 20)
    private String board;

    @Id
    @Column(name = "period_type", length = 10)
    private String periodType;

    @Id
    @Column(name = "period_key", length = 7)
    private String periodKey;

    @Id
    @Column(name = "difficulty_key", nullable = false, columnDefinition = "BIGINT NOT NULL DEFAULT 0")
    private Long difficultyKey;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false,
            columnDefinition = "TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
    private Instant updatedAt;
}
