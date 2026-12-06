package com.limbing.limbing.rank.internal.celebration.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaEntity;
import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaRepository;
import com.limbing.limbing.rank.internal.celebration.domain.TierCelebration;
import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;
import com.limbing.limbing.rank.internal.tier.TierRank;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.user.Tier;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 승급 연출을 본 뒤의 확인 (RANK-009). 멱등하다 — 받은 티어가 저장값보다 높을 때만 덮어쓴다.
 *
 * <p>받은 티어는 현재 티어로 상한한다. 조회 뒤 강등된 사용자의 늦은 seen 이 축하한 티어를 옛 티어로 되돌리면 같은 티어로
 * 재승급해도 축하하지 못한다. 위조된 seen(MASTER)도 같은 이유로 막는다. 상한의 근거는 조회와 같은 {@code rank_user_ratings}
 * 판정이다 — 스냅샷 점수로 상한하면 반영과 비동기 평가 사이의 seen 이 잘려 연출이 두 번 뜬다. 언랭크면 무시한다.
 *
 * <p>스냅샷 행을 잠그는 이유는 평가와의 직렬화다. 평가가 강등으로 내리는 쓰기와 seen 이 올리는 쓰기가 겹치면 한쪽이
 * 다른 쪽을 지운다. 격리 수준·timeout 의 이유는 {@code RatingAchievementEvaluator#evaluate} 와 같다.
 */
@Service
@RequiredArgsConstructor
public class TierCelebrationSeenService {

    private final AchievementSnapshotJpaRepository snapshotRepository;
    private final UserRatingJpaRepository userRatingJpaRepository;
    private final TierResolver tierResolver;

    @Transactional(isolation = Isolation.READ_COMMITTED,
            timeoutString = "${limbing.rank.achievement.evaluation-timeout-seconds:5}")
    public void markSeen(Long userId, Tier seenTier) {
        AchievementSnapshotJpaEntity snapshot = snapshotRepository.ensureAndLock(userId);
        Tier currentTier = currentTierOf(userId);
        if (currentTier == null) {
            return;
        }
        Tier cappedTier = seenTier.ordinal() > currentTier.ordinal() ? currentTier : seenTier;
        snapshot.updateCelebratedTier(TierCelebration.seen(cappedTier, snapshot.getCelebratedTier()));
    }

    private Tier currentTierOf(Long userId) {
        TierRank current = userRatingJpaRepository.findById(userId)
                .map(rating -> tierResolver.resolve(rating.getRatingScore(), rating.getRatingSampleCount()))
                .orElse(null);
        return current == null ? null : current.tier();
    }
}
