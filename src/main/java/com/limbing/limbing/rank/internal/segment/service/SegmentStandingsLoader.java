package com.limbing.limbing.rank.internal.segment.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 세그먼트 보드 전체 순위 캐시 (RANK-005 ⑧, 10.1 ⑨). 계산은 {@link SegmentStandingsCalculator} 가 한다.
 *
 * <p>캐시 키에 기간의 시작일을 넣는다 — {@code MONTH} 만 적으면 월말 직전에 만든 순위가 다음 달 첫 10분 동안
 * 새 달의 순위로 나간다.
 *
 * <p>[트랜잭션을 열지 않는다] 캐시 조회·저장(Redis)을 트랜잭션 밖에서 하기 위해서다. DB 읽기는 캐시 미스일 때
 * 계산기의 메서드마다 짧은 트랜잭션으로 일어난다. KOG·Champion 축은 계산 도중에 집계 캐시({@link #completions})를
 * 한 번 더 거치므로, 계산을 한 트랜잭션으로 묶지 않고 그 앞뒤를 계산기에 따로 맡긴다.
 */
@Component
@RequiredArgsConstructor
class SegmentStandingsLoader {

    private static final String KOG_BOARD = "segment-kog";
    private static final String PACE_PUSHER_BOARD = "segment-pace-pusher";
    private static final String CHAMPION_AXIS_BOARD = "segment-champion-axis";
    private static final String CHAMPION_BOARD = "segment-champion";
    private static final String COMPLETIONS = "segment-completions";

    private final RankCacheAdapter rankCacheAdapter;
    private final SegmentStandingsCalculator calculator;

    KogStandings kog(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(KOG_BOARD, gymId, period, window.startInclusive()),
                KogStandings.class,
                () -> computeKog(gymId, period, window));
    }

    PacePusherStandings pacePusher(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(PACE_PUSHER_BOARD, gymId, period, window.startInclusive()),
                PacePusherStandings.class,
                () -> calculator.pacePusher(gymId, period, window));
    }

    ChampionAxis championAxis(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(CHAMPION_AXIS_BOARD, gymId, period, window.startInclusive()),
                ChampionAxis.class,
                () -> computeChampionAxis(gymId, period, window));
    }

    ChampionStandings champion(Long gymId, SegmentPeriod period, ClimbDateWindow window, Long gymDifficultyId) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(CHAMPION_BOARD, gymId, period, window.startInclusive(), gymDifficultyId),
                ChampionStandings.class,
                () -> calculator.champion(gymId, window, gymDifficultyId));
    }

    /**
     * 성취 평가용 비캐시 순위 (RANK-008). 캐시는 10분 TTL 이라 방금 공개한 기록이 빠진 순위를 읽게 되고,
     * 그 순위로 TOP3 플래그를 쓰면 진입을 놓치거나 밀려나지 않은 사람을 내린다. 평가 트랜잭션 안에서 불린다.
     */
    KogStandings kogFresh(Long gymId, ClimbDateWindow window) {
        if (!calculator.hasMappedDifficulty(gymId)) {
            return KogStandings.unavailable();
        }
        return calculator.rankKog(calculator.completions(gymId, window));
    }

    PacePusherStandings pacePusherFresh(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return calculator.pacePusher(gymId, period, window);
    }

    ChampionStandings championFresh(Long gymId, ClimbDateWindow window, Long gymDifficultyId) {
        return calculator.champion(gymId, window, gymDifficultyId);
    }

    private KogStandings computeKog(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        if (!calculator.hasMappedDifficulty(gymId)) {
            return KogStandings.unavailable();
        }
        return calculator.rankKog(completions(gymId, period, window).rows());
    }

    /**
     * KOG 와 Champion 칩이 같은 집계를 쓴다. 따로 캐시해 두면 메인처럼 두 보드가 한 요청에서 모두 캐시 미스여도
     * 집계 쿼리는 한 번이다.
     */
    private DifficultyCompletions completions(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(COMPLETIONS, gymId, period, window.startInclusive()),
                DifficultyCompletions.class,
                () -> new DifficultyCompletions(calculator.completions(gymId, window)));
    }

    /**
     * 칩은 탈퇴자를 뺀 모집단의 완등으로 정한다 — 탈퇴자만 완등한 난이도를 칩으로 내면 누르자마자 빈 보드다.
     */
    private ChampionAxis computeChampionAxis(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        List<ChampionAxis.Difficulty> difficulties = calculator.championAxisDifficulties(gymId);
        List<UserDifficultyCompletionRow> rows = completions(gymId, period, window).rows();
        Set<Long> activeUserIds =
                calculator.activeUserIds(rows.stream().map(UserDifficultyCompletionRow::userId).toList());
        Set<Long> completedDifficultyIds = rows.stream()
                .filter(row -> row.gymDifficultyId() != null && activeUserIds.contains(row.userId()))
                .map(UserDifficultyCompletionRow::gymDifficultyId)
                .collect(Collectors.toSet());
        List<ChampionAxis.Difficulty> chips = difficulties.stream()
                .filter(difficulty -> completedDifficultyIds.contains(difficulty.gymDifficultyId()))
                .toList();
        return new ChampionAxis(difficulties, chips);
    }
}
