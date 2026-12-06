package com.limbing.limbing.rank.internal.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardBandRankReader;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardEntry;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardPopulation;
import com.limbing.limbing.rank.internal.leaderboard.service.LoadRatedUserPort;
import com.limbing.limbing.user.UserApi;

/**
 * RANK-008 B 의 상한 순위 판독이 화면 순위({@link LeaderboardPopulation#standing})와 같은 정의인지 본다.
 * 최대 구간 이하면 값이 같고, 초과면 판독기는 null 이다.
 */
@DisplayName("LeaderboardBandRankReader 단위 테스트")
class LeaderboardBandRankReaderTest {

    private static final Comparator<LeaderboardEntry> LEADERBOARD_ORDER = Comparator
            .comparing(LeaderboardEntry::ratingScore).reversed()
            .thenComparing(LeaderboardEntry::userId);

    private final List<LeaderboardEntry> rated = new ArrayList<>();
    private final Set<Long> activeUserIds = new HashSet<>();
    private final UserApi userApi = mock(UserApi.class);
    private final LeaderboardBandRankReader reader = new LeaderboardBandRankReader(new InMemoryRatedUsers(), userApi);

    @BeforeEach
    void setUp() {
        given(userApi.getActiveUserIds(anyCollection())).willAnswer(invocation -> {
            Collection<Long> candidates = invocation.getArgument(0);
            return candidates.stream().filter(activeUserIds::contains).collect(Collectors.toSet());
        });
    }

    @Test
    @DisplayName("최대 구간 이하의 순위는 리더보드 화면 순위와 같고, 초과면 null 이다")
    void shouldMatchPopulationRank_whenWithinMaxBand() {
        // given: 동점·비ACTIVE 가 섞인 30명. 3의 배수 ID 는 비ACTIVE, 점수는 5명씩 동점이다
        for (long userId = 1; userId <= 30; userId++) {
            rate(userId, String.valueOf(1000 - (userId - 1) / 5 * 10), userId % 3 != 0);
        }
        int maxBand = 10;
        LeaderboardPopulation population = new LeaderboardPopulation(rated.stream()
                .filter(entry -> activeUserIds.contains(entry.userId()))
                .sorted(LEADERBOARD_ORDER)
                .toList());

        for (LeaderboardEntry entry : population.entries()) {
            // when
            Long rank = reader.readRankWithin(entry.userId(), entry.ratingScore(), maxBand);

            // then
            long expected = population.standing(entry.ratingScore(), null).rank();
            if (expected <= maxBand) {
                assertThat(rank).as("userId=%d", entry.userId()).isEqualTo(expected);
            } else {
                assertThat(rank).as("userId=%d", entry.userId()).isNull();
            }
        }
    }

    @Test
    @DisplayName("동점자는 같은 순위다")
    void shouldShareRank_whenTied() {
        // given
        rate(1L, "500.0", true);
        rate(2L, "400.0", true);
        rate(3L, "400.0", true);
        rate(4L, "300.0", true);

        // when
        Long second = reader.readRankWithin(2L, new BigDecimal("400.0"), 100);
        Long tied = reader.readRankWithin(3L, new BigDecimal("400.0"), 100);
        Long fourth = reader.readRankWithin(4L, new BigDecimal("300.0"), 100);

        // then
        assertThat(second).isEqualTo(2L);
        assertThat(tied).isEqualTo(2L);
        assertThat(fourth).isEqualTo(4L);
    }

    @Test
    @DisplayName("본인이 비ACTIVE 면 null 이다")
    void shouldReturnNull_whenSelfInactive() {
        // given
        rate(1L, "500.0", false);

        // when
        Long rank = reader.readRankWithin(1L, new BigDecimal("500.0"), 100);

        // then
        assertThat(rank).isNull();
    }

    @Test
    @DisplayName("언랭크면 null 이다")
    void shouldReturnNull_whenUnranked() {
        // given
        activeUserIds.add(1L);

        // when
        Long rank = reader.readRankWithin(1L, null, 100);

        // then
        assertThat(rank).isNull();
    }

    @Test
    @DisplayName("비ACTIVE 상위자는 세지 않아 키셋 페이지를 넘겨 읽는다")
    void shouldSkipInactive_whenHigherPageHasInactiveUsers() {
        // given: 위에 비ACTIVE 5명, ACTIVE 2명. 페이지 크기(최대 구간 3)보다 상위자가 많다
        for (long userId = 1; userId <= 5; userId++) {
            rate(userId, "900.0", false);
        }
        rate(6L, "800.0", true);
        rate(7L, "700.0", true);
        rate(8L, "600.0", true);

        // when
        Long rank = reader.readRankWithin(8L, new BigDecimal("600.0"), 3);

        // then
        assertThat(rank).isEqualTo(3L);
    }

    @Test
    @DisplayName("ACTIVE 상위자가 최대 구간에 닿으면 null 이다")
    void shouldReturnNull_whenActiveHigherReachesMaxBand() {
        // given
        rate(1L, "900.0", true);
        rate(2L, "800.0", true);
        rate(3L, "700.0", true);
        rate(4L, "600.0", true);

        // when
        Long rank = reader.readRankWithin(4L, new BigDecimal("600.0"), 3);

        // then
        assertThat(rank).isNull();
    }

    private void rate(Long userId, String score, boolean active) {
        rated.add(new LeaderboardEntry(userId, new BigDecimal(score), 10));
        if (active) {
            activeUserIds.add(userId);
        }
    }

    /** 리포지토리의 키셋 조회와 같은 정렬·조건을 메모리에서 흉내 낸다. */
    private final class InMemoryRatedUsers implements LoadRatedUserPort {

        @Override
        public List<LeaderboardEntry> findAllRated() {
            return rated.stream().sorted(LEADERBOARD_ORDER).toList();
        }

        @Override
        public List<LeaderboardEntry> findRatedAbove(BigDecimal ratingScore, BigDecimal afterScore, Long afterUserId,
                                                     int limit) {
            return rated.stream()
                    .sorted(LEADERBOARD_ORDER)
                    .filter(entry -> entry.ratingScore().compareTo(ratingScore) > 0)
                    .filter(entry -> afterScore == null || afterUserId == null
                            || entry.ratingScore().compareTo(afterScore) < 0
                            || (entry.ratingScore().compareTo(afterScore) == 0 && entry.userId() > afterUserId))
                    .limit(limit)
                    .toList();
        }
    }
}
