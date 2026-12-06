package com.limbing.limbing.rank.internal.achievement.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.achievement.domain.RatingSnapshotState;
import com.limbing.limbing.rank.internal.config.RankAchievementProperties;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardBandRankReader;
import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.user.UserRatingInfo;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 성취 스냅샷과 비교할 현재 상태 (RANK-008 A·B·D). 알리는 평가와 알리지 않는 덮어쓰기가 함께 쓴다 —
 * 두 경로가 다른 값을 쓰면 덮어쓴 스냅샷이 다음 평가에서 거짓 전이를 만든다.
 *
 * <p>언랭크의 점수는 null 로 둔다. 배포 백필(V110)이 표본 1 개 이상일 때만 점수를 채우는 것과 같은 표현이다.
 */
@Component
@RequiredArgsConstructor
public class RatingSnapshotStateReader {

    private final UserRatingQueryService userRatingQueryService;
    private final LeaderboardBandRankReader leaderboardBandRankReader;
    private final PersonalBestScoreReader personalBestScoreReader;
    private final RankAchievementProperties properties;

    public RatingSnapshotState read(Long userId) {
        UserRatingInfo rating = userRatingQueryService.getRating(userId);
        BigDecimal rankedScore = rating.tier() == null ? null : rating.score();
        Long leaderboardRank = leaderboardBandRankReader.readRankWithin(userId, rankedScore,
                properties.maxLeaderboardBand());
        return new RatingSnapshotState(rankedScore, leaderboardRank,
                personalBestScoreReader.read(userId).orElse(null));
    }
}
