package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.rank.internal.segment.service.SegmentTop3Transition;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionStandings.ChampionStanding;

class SegmentTop3TransitionTest {

    private static final long ME = 1L;
    private static final long FIRST = 2L;
    private static final long SECOND = 3L;
    private static final long TIED_A = 4L;
    private static final long TIED_B = 5L;

    @Test
    @DisplayName("공동 3위 두 명이 함께 밀려나면 둘 다 이탈로 판정된다")
    void shouldDropBothTiedThirds_whenBothPushedOutTogether() {
        // given
        List<ChampionStanding> standings = List.of(
                standing(1, FIRST, 9),
                standing(2, SECOND, 8),
                standing(3, ME, 7),
                standing(4, TIED_A, 6),
                standing(4, TIED_B, 6));
        Set<Long> flagged = Set.of(FIRST, SECOND, TIED_A, TIED_B);

        // when
        SegmentTop3Transition transition = SegmentTop3Transition.evaluate(ME, standings, flagged);

        // then
        assertThat(transition.entered()).isTrue();
        assertThat(transition.enteredRank()).isEqualTo(3L);
        assertThat(transition.droppedUserIds()).containsExactlyInAnyOrder(TIED_A, TIED_B);
    }

    @Test
    @DisplayName("동점으로 3위 안에 들면 진입이고 함께 3위인 사용자는 이탈하지 않는다")
    void shouldEnterWithoutDroppingTiedUser_whenTiedForThird() {
        // given
        List<ChampionStanding> standings = List.of(
                standing(1, FIRST, 9),
                standing(2, SECOND, 8),
                standing(3, ME, 7),
                standing(3, TIED_A, 7));
        Set<Long> flagged = Set.of(FIRST, SECOND, TIED_A);

        // when
        SegmentTop3Transition transition = SegmentTop3Transition.evaluate(ME, standings, flagged);

        // then
        assertThat(transition.enteredRank()).isEqualTo(3L);
        assertThat(transition.droppedUserIds()).isEmpty();
    }

    @Test
    @DisplayName("이미 TOP3 로 표시된 사용자는 순위가 올라도 다시 진입하지 않는다")
    void shouldNotEnterAgain_whenAlreadyFlagged() {
        // given
        List<ChampionStanding> standings = List.of(standing(1, ME, 9), standing(2, FIRST, 8));

        // when
        SegmentTop3Transition transition = SegmentTop3Transition.evaluate(ME, standings, Set.of(ME, FIRST));

        // then
        assertThat(transition.entered()).isFalse();
        assertThat(transition.droppedUserIds()).isEmpty();
    }

    @Test
    @DisplayName("4위 이하이면 진입하지 않고 표시돼 있던 본인 플래그는 이탈로 판정된다")
    void shouldDropMyself_whenFlaggedButNowBelowThird() {
        // given
        List<ChampionStanding> standings = List.of(
                standing(1, FIRST, 9),
                standing(2, SECOND, 8),
                standing(3, TIED_A, 7),
                standing(4, ME, 6));

        // when
        SegmentTop3Transition transition = SegmentTop3Transition.evaluate(ME, standings, Set.of(ME));

        // then
        assertThat(transition.entered()).isFalse();
        assertThat(transition.droppedUserIds()).containsExactly(ME);
    }

    @Test
    @DisplayName("순위에서 사라진 사용자(탈퇴 등)는 플래그가 켜져 있으면 이탈로 판정된다")
    void shouldDropFlaggedUser_whenAbsentFromStandings() {
        // given
        List<ChampionStanding> standings = List.of(standing(1, ME, 9));

        // when
        SegmentTop3Transition transition = SegmentTop3Transition.evaluate(ME, standings, Set.of(FIRST));

        // then
        assertThat(transition.enteredRank()).isEqualTo(1L);
        assertThat(transition.droppedUserIds()).containsExactly(FIRST);
    }

    private static ChampionStanding standing(long rank, long userId, int completedCount) {
        return new ChampionStanding(rank, userId, BigDecimal.valueOf(completedCount), null);
    }
}
