package com.limbing.limbing.rank.internal.celebration.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaEntity;
import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaRepository;
import com.limbing.limbing.rank.internal.celebration.dto.TierCelebrationResponse;
import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;
import com.limbing.limbing.rank.internal.tier.TierRank;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.user.Tier;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 승급 연출 조회 (RANK-009). 모든 포그라운드 복귀마다 불리므로 PK 조회 두 번으로 끝낸다.
 *
 * <p>언랭크 판정은 {@link TierResolver} 에 맡긴다 — 프로필 티어·성취 평가와 같은 조건이어야 화면이 어긋나지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TierCelebrationQueryService {

    private final UserRatingJpaRepository userRatingJpaRepository;
    private final AchievementSnapshotJpaRepository snapshotRepository;
    private final TierResolver tierResolver;

    public TierCelebrationResponse getTierCelebration(Long userId) {
        TierRank current = userRatingJpaRepository.findById(userId)
                .map(rating -> tierResolver.resolve(rating.getRatingScore(), rating.getRatingSampleCount()))
                .orElse(null);
        Tier celebratedTier = snapshotRepository.findById(userId)
                .map(AchievementSnapshotJpaEntity::getCelebratedTier)
                .orElse(null);
        return TierCelebrationResponse.of(current, celebratedTier);
    }
}
