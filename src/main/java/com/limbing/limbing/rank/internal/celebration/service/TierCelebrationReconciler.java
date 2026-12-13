package com.limbing.limbing.rank.internal.celebration.service;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaEntity;
import com.limbing.limbing.rank.internal.celebration.domain.TierCelebration;
import com.limbing.limbing.rank.internal.tier.TierRank;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.user.Tier;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 레이팅 평가 뒤 성취 스냅샷의 축하한 티어를 자동 갱신한다 (RANK-009). 알리는 평가와 알리지 않는 덮어쓰기가
 * 함께 쓴다 — 강등·언랭크 정리는 트리거와 무관하게 상태가 맞아야 한다.
 *
 * <p>호출자가 잠근 스냅샷 행 안에서 돈다. 트랜잭션은 호출자의 것이다.
 */
@Component
@RequiredArgsConstructor
public class TierCelebrationReconciler {

    private final TierResolver tierResolver;

    /**
     * 축하한 티어를 갱신하고, 이 평가로 연출이 새로 pending 이 됐으면(false → true) 그 티어를 돌려준다.
     * 이미 pending 이던 사용자가 더 오른 경우는 비어 있다 — 연출은 마지막 티어로 한 번만 뜨며 첫 신호가 이미 나갔다.
     *
     * @param previousScore 직전 평가가 남긴 스냅샷 점수. 호출자가 스냅샷을 덮어쓰기 전에 읽어 넘긴다
     * @param currentScore  이번 평가의 점수. 언랭크면 null
     */
    public Optional<Tier> applyRatingChange(AchievementSnapshotJpaEntity snapshot, BigDecimal previousScore,
                                            BigDecimal currentScore) {
        Tier previousTier = tierOf(previousScore);
        Tier currentTier = tierOf(currentScore);
        boolean pendingBefore = TierCelebration.isPending(previousTier, snapshot.getCelebratedTier());

        snapshot.updateCelebratedTier(TierCelebration.adjustedByCurrentTier(currentTier, snapshot.getCelebratedTier()));

        boolean pendingAfter = TierCelebration.isPending(currentTier, snapshot.getCelebratedTier());
        return !pendingBefore && pendingAfter ? Optional.of(currentTier) : Optional.empty();
    }

    /** 스냅샷은 언랭크면 점수를 비워 두므로 점수가 있으면 표본 게이트를 통과한 레이팅이다. */
    private Tier tierOf(BigDecimal ratingScore) {
        if (ratingScore == null) {
            return null;
        }
        TierRank rank = tierResolver.resolve(ratingScore, 1);
        return rank == null ? null : rank.tier();
    }
}
