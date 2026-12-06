package com.limbing.limbing.rank.internal.achievement.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.internal.tier.TierRank;
import com.limbing.limbing.rank.internal.tier.TierResolver;

/**
 * [DOMAIN] 스냅샷 → 현재 상태의 전이에서 새로 달성한 성취를 고른다 (RANK-008 A·B·D).
 *
 * <p>스프링 빈 설정이 아니라 평범한 객체다 — 컷 표와 구간을 생성자로 받아 판정을 컨테이너 없이 검증한다.
 *
 * <p>같은 상태나 강등·이탈은 성취가 아니다. 그 상태는 호출자가 스냅샷에 덮어써 두고, 다시 오르면 그때 다시 성취가 된다.
 */
public final class AchievementTransitions {

    private final TierResolver tierResolver;
    private final List<Integer> leaderboardBands;

    /** {@code leaderboardBands} 는 양수·오름차순·중복 없음으로 검증된 목록이다. 그 검증은 property 바인딩 시점에 끝난다. */
    public AchievementTransitions(TierResolver tierResolver, List<Integer> leaderboardBands) {
        if (leaderboardBands == null || leaderboardBands.isEmpty()) {
            throw new IllegalArgumentException("leaderboard bands must not be empty");
        }
        this.tierResolver = tierResolver;
        this.leaderboardBands = List.copyOf(leaderboardBands);
    }

    /** 결과는 {@link RankAchievement#priority()} 오름차순이다. 한 평가의 성취는 모두 같은 {@code occurrenceKey} 를 쓴다. */
    public List<RankAchievement> unlocked(AchievementBaseline baseline, RatingSnapshotState current,
                                          String occurrenceKey) {
        List<RankAchievement> achievements = new ArrayList<>(3);
        tierPromotion(baseline.ratingScore(), current.ratingScore(), occurrenceKey).ifPresent(achievements::add);
        bandEntry(baseline.leaderboardRank(), current.leaderboardRank(), occurrenceKey).ifPresent(achievements::add);
        personalBestUpdate(baseline.pbScoreValue(), current.personalBest(), occurrenceKey)
                .ifPresent(achievements::add);
        return List.copyOf(achievements);
    }

    /** 티어·디비전의 순서는 컷 하한의 순서와 같다. 언랭크(null)는 어느 티어보다 낮다. */
    private Optional<RankAchievement> tierPromotion(BigDecimal previousScore, BigDecimal currentScore,
                                                    String occurrenceKey) {
        TierRank current = resolve(currentScore);
        if (current == null) {
            return Optional.empty();
        }
        TierRank previous = resolve(previousScore);
        if (previous != null && current.floor().compareTo(previous.floor()) <= 0) {
            return Optional.empty();
        }
        return Optional.of(new RankAchievement.TierPromoted(occurrenceKey, current.tier().name(),
                current.division(), currentScore));
    }

    private Optional<RankAchievement> bandEntry(Long previousRank, Long currentRank, String occurrenceKey) {
        int current = bandIndexOf(currentRank);
        if (current < 0) {
            return Optional.empty();
        }
        int previous = bandIndexOf(previousRank);
        if (previous >= 0 && current >= previous) {
            return Optional.empty();
        }
        return Optional.of(new RankAchievement.LeaderboardBandEntered(occurrenceKey, leaderboardBands.get(current),
                currentRank));
    }

    private static Optional<RankAchievement> personalBestUpdate(Integer previousScoreValue, PersonalBestScore current,
                                                                String occurrenceKey) {
        if (current == null) {
            return Optional.empty();
        }
        if (previousScoreValue != null && current.scoreValue() <= previousScoreValue) {
            return Optional.empty();
        }
        return Optional.of(new RankAchievement.PersonalBestUpdated(occurrenceKey, current.scoreValue(),
                current.standardDifficultyId(), current.difficultyName(), current.recordId(), current.climbDate()));
    }

    /** 스냅샷은 언랭크면 점수를 비워 두므로 점수가 있으면 표본 게이트를 통과한 레이팅이다. */
    private TierRank resolve(BigDecimal ratingScore) {
        return ratingScore == null ? null : tierResolver.resolve(ratingScore, 1);
    }

    /** 순위가 들어가는 가장 좋은(작은) 구간의 위치. 순위가 없거나 최대 구간 밖이면 -1 이다. */
    private int bandIndexOf(Long rank) {
        if (rank == null) {
            return -1;
        }
        for (int i = 0; i < leaderboardBands.size(); i++) {
            if (rank <= leaderboardBands.get(i)) {
                return i;
            }
        }
        return -1;
    }
}
