package com.limbing.limbing.rank.internal.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.rank.internal.util.Ranking.Entry;
import com.limbing.limbing.rank.internal.util.Ranking.Ranked;

@DisplayName("Ranking 단위 테스트")
class RankingTest {

    @Test
    @DisplayName("점수가 같으면 같은 순위이고 다음 순위는 동순위 인원만큼 건너뛴다")
    void shouldAssignCompetitionRanks_whenScoresTie() {
        // given
        List<Entry> entries = List.of(
                entry(4L, "80.0"), entry(3L, "90.0"), entry(1L, "100.0"), entry(2L, "90.0"));

        // when
        List<Ranked<Entry>> ranked = Ranking.rank(entries);

        // then
        assertThat(ranked).extracting(Ranked::rank).containsExactly(1L, 2L, 2L, 4L);
        assertThat(ranked).extracting(r -> r.item().userId()).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    @DisplayName("동순위 안에서는 사용자 ID 오름차순으로 나열한다")
    void shouldOrderByUserIdAscending_whenScoresTie() {
        // given
        List<Entry> entries = List.of(entry(30L, "50.0"), entry(10L, "50.0"), entry(20L, "50.0"));

        // when
        List<Ranked<Entry>> ranked = Ranking.rank(entries);

        // then
        assertThat(ranked).extracting(Ranked::rank).containsOnly(1L);
        assertThat(ranked).extracting(r -> r.item().userId()).containsExactly(10L, 20L, 30L);
    }

    @Test
    @DisplayName("scale 만 다른 같은 점수는 동점으로 본다")
    void shouldTreatAsTie_whenScoresDifferOnlyInScale() {
        // given
        List<Entry> entries = List.of(entry(1L, "90.0"), entry(2L, "90.00"), entry(3L, "89.9"));

        // when
        List<Ranked<Entry>> ranked = Ranking.rank(entries);

        // then
        assertThat(ranked).extracting(Ranked::rank).containsExactly(1L, 1L, 3L);
    }

    @Test
    @DisplayName("행 타입을 그대로 받아 순위만 붙인다")
    void shouldRankArbitraryRows_whenExtractorsGiven() {
        // given
        record ChampionRow(Long userId, long completedCount) {
        }
        List<ChampionRow> rows = List.of(new ChampionRow(7L, 3), new ChampionRow(5L, 5), new ChampionRow(6L, 3));

        // when
        List<Ranked<ChampionRow>> ranked = Ranking.rank(rows, ChampionRow::userId,
                row -> BigDecimal.valueOf(row.completedCount()));

        // then
        assertThat(ranked).extracting(Ranked::rank).containsExactly(1L, 2L, 2L);
        assertThat(ranked).extracting(r -> r.item().userId()).containsExactly(5L, 6L, 7L);
    }

    @Test
    @DisplayName("빈 목록이면 빈 결과다")
    void shouldReturnEmpty_whenNoEntries() {
        // when
        List<Ranked<Entry>> ranked = Ranking.rank(List.of());

        // then
        assertThat(ranked).isEmpty();
    }

    private static Entry entry(Long userId, String score) {
        return new Entry(userId, new BigDecimal(score));
    }
}
