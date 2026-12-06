package com.limbing.limbing.rank.internal.achievement.repository;

import java.math.BigDecimal;
import java.time.Instant;

import com.limbing.limbing.user.Tier;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [INTERNAL] 성취 스냅샷(rank_achievement_snapshots). 사용자당 1행.
 *
 * <p>행은 이 엔티티로 만들지 않는다. {@link AchievementSnapshotJpaRepository#ensureRow} 가 만들고
 * {@link AchievementSnapshotJpaRepository#findForUpdate} 로 잠근 뒤 고친다 — 같은 사용자의 평가를 행 잠금으로
 * 직렬화하려면 잠글 행이 먼저 있어야 하기 때문이다.
 */
@Entity
@Table(name = "rank_achievement_snapshots")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AchievementSnapshotJpaEntity {

    @Id
    @Column(name = "user_id")
    private Long userId;

    /** 언랭크면 null. */
    @Column(name = "rating_score", precision = 10, scale = 1)
    private BigDecimal ratingScore;

    /** 전체 순위가 최대 구간 이하일 때만 값이 있다. 초과·언랭크·비ACTIVE 면 null. */
    @Column(name = "leaderboard_rank")
    private Long leaderboardRank;

    /** 매핑된 영상 완등이 없으면 null. */
    @Column(name = "pb_score_value")
    private Integer pbScoreValue;

    /** 마지막으로 승급 연출을 본 티어(RANK-009). 언랭크·미연출이면 null. 디비전은 두지 않는다. */
    @Enumerated(EnumType.STRING)
    @Column(name = "celebrated_tier", length = 10)
    private Tier celebratedTier;

    /** 성취가 나온 평가의 발생 번호. 알림 dedup 키에 들어가므로 되돌리지 않는다. */
    @Column(name = "achievement_seq", nullable = false, columnDefinition = "BIGINT NOT NULL DEFAULT 0")
    private long achievementSeq;

    /** DB 가 관리한다(ON UPDATE). 엔티티가 쓰면 낡은 값을 명시 대입해 ON UPDATE 가 동작하지 않는다. */
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false,
            columnDefinition = "TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
    private Instant updatedAt;

    public void overwrite(BigDecimal ratingScore, Long leaderboardRank, Integer pbScoreValue) {
        this.ratingScore = ratingScore;
        this.leaderboardRank = leaderboardRank;
        this.pbScoreValue = pbScoreValue;
    }

    public void updateCelebratedTier(Tier celebratedTier) {
        this.celebratedTier = celebratedTier;
    }

    /** 발생 번호를 1 올리고 올린 값을 돌려준다. */
    public long nextAchievementSeq() {
        this.achievementSeq += 1;
        return this.achievementSeq;
    }
}
