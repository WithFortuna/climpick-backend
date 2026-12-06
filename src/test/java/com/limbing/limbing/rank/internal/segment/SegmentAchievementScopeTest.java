package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.rank.internal.achievement.repository.SegmentScopeKey;
import com.limbing.limbing.rank.internal.segment.service.SegmentAchievementScope;
import com.limbing.limbing.rank.internal.segment.service.SegmentBoard;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

class SegmentAchievementScopeTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 21);
    private static final Long DIFFICULTY_ID = 77L;

    @Test
    @DisplayName("이번 달 기록은 KOG·Pace Pusher·Champion 순으로 월간·연간 스코프를 모두 만든다")
    void shouldBuildMonthlyAndYearlyScopesInBoardOrder_whenClimbDateInThisMonth() {
        // given
        LocalDate climbDate = LocalDate.of(2026, 10, 3);

        // when
        List<SegmentAchievementScope> scopes =
                SegmentAchievementScope.forPublishedRecord(TODAY, climbDate, DIFFICULTY_ID);

        // then
        assertThat(scopes)
                .extracting(SegmentAchievementScope::board, SegmentAchievementScope::period,
                        SegmentAchievementScope::periodKey, SegmentAchievementScope::gymDifficultyId)
                .containsExactly(
                        tuple(SegmentBoard.KOG, SegmentPeriod.MONTH, "2026-10", null),
                        tuple(SegmentBoard.KOG, SegmentPeriod.YEAR, "2026", null),
                        tuple(SegmentBoard.PACE_PUSHER, SegmentPeriod.MONTH, "2026-10", null),
                        tuple(SegmentBoard.PACE_PUSHER, SegmentPeriod.YEAR, "2026", null),
                        tuple(SegmentBoard.CHAMPION, SegmentPeriod.MONTH, "2026-10", DIFFICULTY_ID),
                        tuple(SegmentBoard.CHAMPION, SegmentPeriod.YEAR, "2026", DIFFICULTY_ID));
        assertThat(scopes.getFirst().window())
                .isEqualTo(ClimbDateWindow.currentMonth(TODAY));
    }

    @Test
    @DisplayName("지난달 기록은 월간 보드를 판정하지 않고 연간 보드만 판정한다")
    void shouldBuildYearlyScopesOnly_whenClimbDateInLastMonth() {
        // given
        LocalDate climbDate = LocalDate.of(2026, 9, 30);

        // when
        List<SegmentAchievementScope> scopes =
                SegmentAchievementScope.forPublishedRecord(TODAY, climbDate, DIFFICULTY_ID);

        // then
        assertThat(scopes).extracting(SegmentAchievementScope::period).containsOnly(SegmentPeriod.YEAR);
        assertThat(scopes).hasSize(3);
    }

    @Test
    @DisplayName("작년 기록은 어느 보드도 판정하지 않는다")
    void shouldBuildNoScope_whenClimbDateInLastYear() {
        // given
        LocalDate climbDate = LocalDate.of(2025, 12, 31);

        // when
        List<SegmentAchievementScope> scopes =
                SegmentAchievementScope.forPublishedRecord(TODAY, climbDate, DIFFICULTY_ID);

        // then
        assertThat(scopes).isEmpty();
    }

    @Test
    @DisplayName("확정된 난이도가 없으면 Champion 스코프를 만들지 않는다")
    void shouldSkipChampion_whenNoConfirmedDifficulty() {
        // given
        LocalDate climbDate = LocalDate.of(2026, 10, 3);

        // when
        List<SegmentAchievementScope> scopes = SegmentAchievementScope.forPublishedRecord(TODAY, climbDate, null);

        // then
        assertThat(scopes).extracting(SegmentAchievementScope::board)
                .containsOnly(SegmentBoard.KOG, SegmentBoard.PACE_PUSHER);
        assertThat(scopes).extracting(SegmentAchievementScope::difficultyKey)
                .containsOnly(SegmentScopeKey.NO_DIFFICULTY);
    }

    @Test
    @DisplayName("등반일이 없으면 스코프를 만들지 않는다")
    void shouldBuildNoScope_whenClimbDateMissing() {
        // when
        List<SegmentAchievementScope> scopes = SegmentAchievementScope.forPublishedRecord(TODAY, null, DIFFICULTY_ID);

        // then
        assertThat(scopes).isEmpty();
    }

    @Test
    @DisplayName("Champion 이 아닌 보드에 난이도를 주면 거부한다")
    void shouldReject_whenNonChampionScopeHasDifficulty() {
        // when & then
        assertThatThrownBy(() -> new SegmentAchievementScope(SegmentBoard.KOG, SegmentPeriod.MONTH, "2026-10",
                ClimbDateWindow.currentMonth(TODAY), DIFFICULTY_ID))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
