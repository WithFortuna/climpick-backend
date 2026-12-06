package com.limbing.limbing.rank.internal.leaderboard.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.user.UserRatingInfo;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 한 사용자의 리더보드 내 순위 (RANK-003). 목록의 내 카드와 점수 상세가 같은 판정을 쓴다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LeaderboardRankQueryService {

    private final UserRatingQueryService userRatingQueryService;
    private final LeaderboardPopulationLoader leaderboardPopulationLoader;
    private final TierResolver tierResolver;

    /**
     * 모집단은 ACTIVE 이며 레이팅이 산출된 사용자다. 언랭크 판정은 {@link TierResolver} 와 같은 조건이다 —
     * 프로필에 티어가 있으면 리더보드에도 순위가 있어야 한다. 같은 랭크대는 디비전을 무시한 티어 구간이다.
     */
    public Optional<LeaderboardRankInfo> getRank(Long userId) {
        LeaderboardPopulation population = leaderboardPopulationLoader.load();
        if (!population.contains(userId)) {
            return Optional.empty();
        }
        UserRatingInfo rating = userRatingQueryService.getRating(userId);
        if (rating.tier() == null) {
            return Optional.empty();
        }
        LeaderboardStanding standing = population.standing(rating.score(), tierResolver.tierBandOf(rating.score()));
        return Optional.of(new LeaderboardRankInfo(standing.rank(), standing.sameTierRank(), standing.total(),
                standing.sameTierTotal()));
    }
}
