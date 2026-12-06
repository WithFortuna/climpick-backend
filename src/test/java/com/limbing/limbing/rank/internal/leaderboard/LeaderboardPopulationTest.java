package com.limbing.limbing.rank.internal.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardEntry;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardPopulation;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardStanding;
import com.limbing.limbing.rank.internal.tier.TierBand;
import com.limbing.limbing.user.Tier;

/** 리더보드 모집단이 키셋 페이지·순위 카운트·티어 구간을 SQL 과 같은 규칙으로 세는지 본다. */
@DisplayName("리더보드 모집단 단위 테스트")
class LeaderboardPopulationTest {

    /** rating_score DESC, user_id ASC 로 정렬된 모집단. 2·3번이 동점이다. */
    private static final LeaderboardPopulation POPULATION = new LeaderboardPopulation(List.of(
            entry(1L, "1500.0"), entry(2L, "900.0"), entry(3L, "900.0"), entry(4L, "650.0"), entry(5L, "100.0")));
    private static final TierBand GOLD = new TierBand(Tier.GOLD, new BigDecimal("600"), new BigDecimal("1500"));

    @Test
    @DisplayName("키셋 커서 뒤의 행만 자르고, 같은 점수에서는 ID 가 큰 행이 뒤다")
    void shouldPageAfterCursor_whenCursorInsideTieGroup() {
        // when
        List<LeaderboardEntry> first = POPULATION.page(null, null, null, 2);
        List<LeaderboardEntry> afterTie = POPULATION.page(null, new BigDecimal("900.0"), 2L, 2);

        // then
        assertThat(first).extracting(LeaderboardEntry::userId).containsExactly(1L, 2L);
        assertThat(afterTie).extracting(LeaderboardEntry::userId).containsExactly(3L, 4L);
    }

    @Test
    @DisplayName("순위는 나보다 높은 인원 + 1 이고, 앞선 인원은 동점에서 ID 가 작은 사람까지 센다")
    void shouldCountHigherAndAhead_whenScoresTie() {
        // when & then
        assertThat(POPULATION.countHigher(null, new BigDecimal("900.0"))).isEqualTo(1);
        assertThat(POPULATION.countAhead(null, new BigDecimal("900.0"), 3L)).isEqualTo(2);
        assertThat(POPULATION.countAhead(null, new BigDecimal("900.0"), 2L)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 랭크대는 [하한, 다음 티어 하한) 안에서만 세고 전체 순위는 구간과 무관하다")
    void shouldCountWithinBand_whenStandingRequested() {
        // when
        LeaderboardStanding standing = POPULATION.standing(new BigDecimal("650.0"), GOLD);

        // then
        assertThat(standing.total()).isEqualTo(5);
        assertThat(standing.rank()).isEqualTo(4);
        assertThat(standing.sameTierTotal()).isEqualTo(3);
        assertThat(standing.sameTierRank()).isEqualTo(3);
        assertThat(POPULATION.count(GOLD)).isEqualTo(3);
        assertThat(POPULATION.contains(5L)).isTrue();
        assertThat(POPULATION.contains(99L)).isFalse();
    }

    private static LeaderboardEntry entry(long userId, String score) {
        return new LeaderboardEntry(userId, new BigDecimal(score), 10);
    }
}
