package com.limbing.limbing.rank.internal.segment.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.limbing.limbing.rank.internal.achievement.repository.SegmentScopeKey;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

/**
 * [INTERNAL] TOP3 성취를 판정할 보드 하나 (RANK-008 C) — 한 암장 안의 보드 × 기간(× Champion 난이도).
 *
 * @param periodKey       {@code yyyy-MM}(월간) 또는 {@code yyyy}(연간). {@code rank_segment_standings.period_key}
 * @param gymDifficultyId Champion 만 채운다. 나머지 보드는 null 이고 {@code difficulty_key} 는
 *                        {@link SegmentScopeKey#NO_DIFFICULTY} 다(PK 컬럼이라 NULL 불가)
 */
public record SegmentAchievementScope(SegmentBoard board, SegmentPeriod period, String periodKey,
                                      ClimbDateWindow window, Long gymDifficultyId) {

    private static final List<SegmentBoard> BOARD_ORDER =
            List.of(SegmentBoard.KOG, SegmentBoard.PACE_PUSHER, SegmentBoard.CHAMPION);
    private static final List<SegmentPeriod> PERIOD_ORDER = List.of(SegmentPeriod.MONTH, SegmentPeriod.YEAR);

    public SegmentAchievementScope {
        Objects.requireNonNull(board, "board");
        Objects.requireNonNull(period, "period");
        if ((board == SegmentBoard.CHAMPION) != (gymDifficultyId != null)) {
            throw new IllegalArgumentException(
                    "gymDifficultyId is required only for CHAMPION: board=" + board + ", gymDifficultyId="
                            + gymDifficultyId);
        }
    }

    /**
     * 기록 하나가 공개될 때 판정할 스코프. 기간은 보드가 지금 보여 주는 이번 달·올해뿐이다 — 지난 기간의 보드는
     * 화면에 없으므로 지난달 {@code climbDate} 기록은 연간 보드만 판정한다.
     *
     * @param today                소유자 timezone 의 오늘(convention 10)
     * @param championDifficultyId 기록 난이도가 이 암장의 확정된 난이도일 때만 채운다. null 이면 Champion 을 판정하지 않는다
     */
    public static List<SegmentAchievementScope> forPublishedRecord(LocalDate today, LocalDate climbDate,
            Long championDifficultyId) {
        if (climbDate == null) {
            return List.of();
        }
        List<SegmentAchievementScope> scopes = new ArrayList<>();
        for (SegmentBoard board : BOARD_ORDER) {
            if (board == SegmentBoard.CHAMPION && championDifficultyId == null) {
                continue;
            }
            Long gymDifficultyId = board == SegmentBoard.CHAMPION ? championDifficultyId : null;
            for (SegmentPeriod period : PERIOD_ORDER) {
                ClimbDateWindow current = period.toClimbDateWindow(today);
                if (current.contains(climbDate)) {
                    scopes.add(new SegmentAchievementScope(board, period,
                            periodKeyOf(period, current.startInclusive()), current, gymDifficultyId));
                }
            }
        }
        return List.copyOf(scopes);
    }

    public static String periodKeyOf(SegmentPeriod period, LocalDate date) {
        return switch (period) {
            case MONTH -> YearMonth.from(date).toString();
            case YEAR -> String.valueOf(date.getYear());
        };
    }

    public long difficultyKey() {
        return gymDifficultyId == null ? SegmentScopeKey.NO_DIFFICULTY : gymDifficultyId;
    }
}
