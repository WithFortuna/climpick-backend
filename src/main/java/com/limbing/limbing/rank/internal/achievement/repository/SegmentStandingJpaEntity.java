package com.limbing.limbing.rank.internal.achievement.repository;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [INTERNAL] 세그먼트 보드 TOP3 플래그(rank_segment_standings). 스코프 × 사용자당 1행.
 *
 * <p>읽고 고치기 전에 그 스코프의 잠금 행을 {@link SegmentScopeLockJpaRepository#lockScopes} 로 먼저 잡는다.
 */
@Entity
@Table(name = "rank_segment_standings")
@IdClass(SegmentStandingId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SegmentStandingJpaEntity {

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

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "in_top3", nullable = false)
    private boolean inTop3;

    /** TOP3 진입 횟수. 재진입 알림의 dedup 키 발생 번호라 줄이지 않는다. */
    @Column(name = "entered_count", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 0")
    private int enteredCount;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false,
            columnDefinition = "TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
    private Instant updatedAt;

    @Builder
    public SegmentStandingJpaEntity(SegmentScopeKey scope, Long userId, boolean inTop3, int enteredCount) {
        this.gymId = scope.getGymId();
        this.board = scope.getBoard();
        this.periodType = scope.getPeriodType();
        this.periodKey = scope.getPeriodKey();
        this.difficultyKey = scope.getDifficultyKey();
        this.userId = userId;
        this.inTop3 = inTop3;
        this.enteredCount = enteredCount;
    }

    /** 플래그를 올리고 진입 횟수를 1 올린 값을 돌려준다. */
    public int enterTop3() {
        this.inTop3 = true;
        this.enteredCount += 1;
        return this.enteredCount;
    }

    public void leaveTop3() {
        this.inTop3 = false;
    }
}
