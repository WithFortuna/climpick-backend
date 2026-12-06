package com.limbing.limbing.rank.internal.tier;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaEntity;
import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;
import com.limbing.limbing.rank.internal.util.InClauseChunks;
import com.limbing.limbing.user.UserRatingApi;
import com.limbing.limbing.user.UserRatingInfo;
import com.limbing.limbing.user.UserTierInfo;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] user 모듈이 선언한 {@link UserRatingApi} 의 구현. 프로필·클라이밍 카드·랭크 행이 같은 판정을 쓴다.
 *
 * <p>{@code UserApi} 를 주입받지 않는다 — user 의 서비스가 이 빈을 주입받으므로 생성자 순환이 생긴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserRatingQueryService implements UserRatingApi {

    private final UserRatingJpaRepository userRatingJpaRepository;
    private final TierResolver tierResolver;

    @Override
    public UserRatingInfo getRating(Long userId) {
        return userRatingJpaRepository.findById(userId)
                .map(this::toRatingInfo)
                .orElseGet(UserRatingInfo::unrated);
    }

    /** 언랭크 판정을 {@link TierResolver} 에 맡긴다 — 프로필 티어와 같은 조건이어야 두 화면이 어긋나지 않는다. */
    @Override
    public Optional<UserTierInfo> getTier(Long userId) {
        return userRatingJpaRepository.findById(userId).map(this::toTierInfo);
    }

    @Override
    public Map<Long, UserTierInfo> getTiers(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, UserTierInfo> tiers = new LinkedHashMap<>();
        InClauseChunks.split(userIds).stream()
                .flatMap(chunk -> userRatingJpaRepository.findAllById(chunk).stream())
                .forEach(rating -> {
                    UserTierInfo tier = toTierInfo(rating);
                    if (tier != null) {
                        tiers.put(rating.getUserId(), tier);
                    }
                });
        return tiers;
    }

    private UserRatingInfo toRatingInfo(UserRatingJpaEntity rating) {
        return new UserRatingInfo(rating.getRatingScore(), rating.getRatingSampleCount(),
                rating.getUnmappedGymIds(), toTierInfo(rating));
    }

    /** 언랭크면 null 이다. {@code Optional.map} 이 null 을 empty 로 접는다. */
    private UserTierInfo toTierInfo(UserRatingJpaEntity rating) {
        TierRank rank = tierResolver.resolve(rating.getRatingScore(), rating.getRatingSampleCount());
        if (rank == null) {
            return null;
        }
        return new UserTierInfo(rank.tier().name(), rank.division(), rating.getRatingScore(), rank.floor(),
                rank.nextFloor(), rank.pointsToNext());
    }
}
