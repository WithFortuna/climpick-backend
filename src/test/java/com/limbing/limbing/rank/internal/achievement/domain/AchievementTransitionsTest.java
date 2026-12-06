package com.limbing.limbing.rank.internal.achievement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.RankAchievement.LeaderboardBandEntered;
import com.limbing.limbing.rank.RankAchievement.PersonalBestUpdated;
import com.limbing.limbing.rank.RankAchievement.TierPromoted;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.rank.internal.tier.TierResolver.TierCut;
import com.limbing.limbing.user.Tier;

/** RANK-008 단일 전이 규칙: "스냅샷 < 현재" 일 때만 성취다. 같은 상태·강등·이탈은 0 건이다. */
@DisplayName("AchievementTransitions 단위 테스트")
class AchievementTransitionsTest {

    private static final String KEY = "7:3";

    /** 브론즈 III·II, 실버 III 만 둔 작은 컷 표. 판정 규칙은 표 크기와 무관하다. */
    private static final TierResolver TIER_RESOLVER = new TierResolver(List.of(
            new TierCut(Tier.BRONZE, 3, new BigDecimal("0")),
            new TierCut(Tier.BRONZE, 2, new BigDecimal("70")),
            new TierCut(Tier.SILVER, 3, new BigDecimal("200"))));

    private final AchievementTransitions transitions =
            new AchievementTransitions(TIER_RESOLVER, List.of(1, 3, 10, 50, 100));

    @Test
    @DisplayName("언랭크에서 브론즈 III 가 되면 티어 승급이다")
    void shouldUnlockTierPromotion_whenUnrankedBecomesBronzeThree() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(AchievementBaseline.empty(),
                state("10.0", null, null), KEY);

        // then
        assertThat(unlocked).containsExactly(new TierPromoted(KEY, "BRONZE", 3, new BigDecimal("10.0")));
    }

    @Test
    @DisplayName("같은 티어에서 디비전이 오르면 승급이다")
    void shouldUnlockTierPromotion_whenDivisionRises() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("50.0", null, null),
                state("70.0", null, null), KEY);

        // then
        assertThat(unlocked).containsExactly(new TierPromoted(KEY, "BRONZE", 2, new BigDecimal("70.0")));
    }

    @Test
    @DisplayName("같은 디비전 안에서 점수만 오르면 승급이 아니다")
    void shouldUnlockNothing_whenScoreRisesWithinDivision() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("10.0", null, null),
                state("69.9", null, null), KEY);

        // then
        assertThat(unlocked).isEmpty();
    }

    @Test
    @DisplayName("강등은 성취가 아니다")
    void shouldUnlockNothing_whenTierDrops() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("210.0", null, null),
                state("150.0", null, null), KEY);

        // then
        assertThat(unlocked).isEmpty();
    }

    @Test
    @DisplayName("언랭크로 떨어지는 것은 성취가 아니다")
    void shouldUnlockNothing_whenBecomesUnranked() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("210.0", 5L, 40),
                state(null, null, null), KEY);

        // then
        assertThat(unlocked).isEmpty();
    }

    @Test
    @DisplayName("처음 구간에 들어가면 그 구간 진입이다")
    void shouldUnlockBandEntry_whenFirstEntersBand() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("10.0", null, null),
                state("10.0", 42L, null), KEY);

        // then
        assertThat(unlocked).containsExactly(new LeaderboardBandEntered(KEY, 50, 42L));
    }

    @Test
    @DisplayName("더 좋은 구간에 들어가면 진입이다")
    void shouldUnlockBandEntry_whenEntersBetterBand() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("10.0", 11L, null),
                state("10.0", 10L, null), KEY);

        // then
        assertThat(unlocked).containsExactly(new LeaderboardBandEntered(KEY, 10, 10L));
    }

    @Test
    @DisplayName("같은 구간 안에서 순위만 오르면 진입이 아니다")
    void shouldUnlockNothing_whenRankRisesWithinBand() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("10.0", 9L, null),
                state("10.0", 4L, null), KEY);

        // then
        assertThat(unlocked).isEmpty();
    }

    @Test
    @DisplayName("구간 밖으로 밀리는 것은 성취가 아니다")
    void shouldUnlockNothing_whenFallsOutOfBand() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("10.0", 3L, null),
                state("10.0", null, null), KEY);

        // then
        assertThat(unlocked).isEmpty();
    }

    @Test
    @DisplayName("1위가 되면 TOP1 구간 진입이다")
    void shouldUnlockTopBand_whenBecomesFirst() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("10.0", 2L, null),
                state("10.0", 1L, null), KEY);

        // then
        assertThat(unlocked).containsExactly(new LeaderboardBandEntered(KEY, 1, 1L));
    }

    @Test
    @DisplayName("PB 점수가 오르면 PB 갱신이다")
    void shouldUnlockPersonalBest_whenScoreValueRises() {
        // given
        PersonalBestScore best = new PersonalBestScore(50, 6L, "V5", 99L, LocalDate.of(2026, 10, 1));

        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline(null, null, 40),
                new RatingSnapshotState(null, null, best), KEY);

        // then
        assertThat(unlocked).containsExactly(
                new PersonalBestUpdated(KEY, 50, 6L, "V5", 99L, LocalDate.of(2026, 10, 1)));
    }

    @Test
    @DisplayName("첫 PB 는 갱신이다")
    void shouldUnlockPersonalBest_whenFirstBest() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(AchievementBaseline.empty(),
                state(null, null, 10), KEY);

        // then
        assertThat(unlocked).singleElement().isInstanceOf(PersonalBestUpdated.class);
    }

    @Test
    @DisplayName("PB 점수가 같거나 낮으면 갱신이 아니다")
    void shouldUnlockNothing_whenScoreValueNotHigher() {
        // when
        List<RankAchievement> same = transitions.unlocked(baseline(null, null, 40), state(null, null, 40), KEY);
        List<RankAchievement> lower = transitions.unlocked(baseline(null, null, 40), state(null, null, 30), KEY);

        // then
        assertThat(same).isEmpty();
        assertThat(lower).isEmpty();
    }

    @Test
    @DisplayName("같은 상태를 다시 평가하면 0 건이다")
    void shouldUnlockNothing_whenStateUnchanged() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(baseline("75.0", 3L, 40),
                state("75.0", 3L, 40), KEY);

        // then
        assertThat(unlocked).isEmpty();
    }

    @Test
    @DisplayName("여러 성취는 티어·리더보드·PB 우선순위 순서로 같은 occurrenceKey 를 쓴다")
    void shouldOrderByPriority_whenSeveralUnlocked() {
        // when
        List<RankAchievement> unlocked = transitions.unlocked(AchievementBaseline.empty(),
                state("210.0", 3L, 40), KEY);

        // then
        assertThat(unlocked).extracting(RankAchievement::priority).containsExactly(1, 2, 4);
        assertThat(unlocked).extracting(RankAchievement::occurrenceKey).containsOnly(KEY);
        assertThat(unlocked.getFirst()).isEqualTo(new TierPromoted(KEY, "SILVER", 3, new BigDecimal("210.0")));
        assertThat(unlocked.get(1)).isEqualTo(new LeaderboardBandEntered(KEY, 3, 3L));
    }

    private static AchievementBaseline baseline(String ratingScore, Long rank, Integer pbScoreValue) {
        return new AchievementBaseline(ratingScore == null ? null : new BigDecimal(ratingScore), rank, pbScoreValue);
    }

    private static RatingSnapshotState state(String ratingScore, Long rank, Integer pbScoreValue) {
        PersonalBestScore best = pbScoreValue == null ? null
                : new PersonalBestScore(pbScoreValue, 1L, "V" + pbScoreValue, 1L, LocalDate.of(2026, 1, 1));
        return new RatingSnapshotState(ratingScore == null ? null : new BigDecimal(ratingScore), rank, best);
    }
}
