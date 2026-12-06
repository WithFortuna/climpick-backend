package com.limbing.limbing.rank.internal.segment.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.GymDifficultyInfo;
import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.rating.RatingFormula;
import com.limbing.limbing.rank.internal.segment.repository.SegmentBoardQueryRepository;
import com.limbing.limbing.rank.internal.segment.repository.UserCompletionRow;
import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;
import com.limbing.limbing.rank.internal.segment.repository.UserVisitRow;
import com.limbing.limbing.rank.internal.segment.service.ChampionStandings.ChampionStanding;
import com.limbing.limbing.rank.internal.segment.service.KogStandings.KogStanding;
import com.limbing.limbing.rank.internal.segment.service.PacePusherStandings.PacePusherStanding;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.PacePusherScoreTable;
import com.limbing.limbing.rank.internal.util.Ranking;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 세그먼트 보드 전체 순위 산출 + 캐시 (RANK-005 ⑧, 10.1 ⑨).
 *
 * <p>캐시 키에 기간의 시작일을 넣는다 — {@code MONTH} 만 적으면 월말 직전에 만든 순위가 다음 달 첫 10분 동안
 * 새 달의 순위로 나간다.
 *
 * <p>탈퇴자는 순위를 매기기 전에 뺀다(10.1 ⑥). 순위를 매긴 뒤 빼면 순위 번호에 구멍이 난다.
 */
@Component
@RequiredArgsConstructor
class SegmentStandingsLoader {

    private static final String KOG_BOARD = "segment-kog";
    private static final String PACE_PUSHER_BOARD = "segment-pace-pusher";
    private static final String CHAMPION_AXIS_BOARD = "segment-champion-axis";
    private static final String CHAMPION_BOARD = "segment-champion";
    private static final String COMPLETIONS = "segment-completions";

    private final SegmentBoardQueryRepository segmentBoardQueryRepository;
    private final RankCacheAdapter rankCacheAdapter;
    private final ClassificationApi classificationApi;
    private final StandardDifficultyApi standardDifficultyApi;
    private final UserApi userApi;
    private final PacePusherScoreTable pacePusherScoreTable;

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
                () -> computePacePusher(gymId, period, window));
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
                () -> computeChampion(gymId, window, gymDifficultyId));
    }

    /**
     * 성취 평가용 비캐시 순위 (RANK-008). 캐시는 10분 TTL 이라 방금 공개한 기록이 빠진 순위를 읽게 되고,
     * 그 순위로 TOP3 플래그를 쓰면 진입을 놓치거나 밀려나지 않은 사람을 내린다.
     */
    KogStandings kogFresh(Long gymId, ClimbDateWindow window) {
        if (!hasMappedDifficulty(gymId)) {
            return KogStandings.unavailable();
        }
        return rankKog(segmentBoardQueryRepository.countCompletionsByUserAndDifficulty(gymId, window));
    }

    PacePusherStandings pacePusherFresh(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return computePacePusher(gymId, period, window);
    }

    ChampionStandings championFresh(Long gymId, ClimbDateWindow window, Long gymDifficultyId) {
        return computeChampion(gymId, window, gymDifficultyId);
    }

    private KogStandings computeKog(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        if (!hasMappedDifficulty(gymId)) {
            return KogStandings.unavailable();
        }
        return rankKog(completions(gymId, period, window).rows());
    }

    /**
     * 통합 난이도 미매핑 암장(SYSTEM-006 ③)은 {@code score_value} 를 낼 수 없어 KOG 가 없다. 일부만 매핑된
     * 암장은 열고, 미매핑 난이도의 기록만 표본에서 뺀다(10.1 ①).
     */
    private boolean hasMappedDifficulty(Long gymId) {
        return classificationApi.getConfirmedDifficulties(gymId).stream()
                .map(GymDifficultyInfo::standardDifficultyId)
                .anyMatch(standardDifficultyId -> standardDifficultyId != null);
    }

    private KogStandings rankKog(List<UserDifficultyCompletionRow> rows) {
        Map<Long, StandardDifficultyInfo> standardByGymDifficulty = standardDifficultiesOf(rows);
        Set<Long> activeUserIds = activeUserIds(rows.stream().map(UserDifficultyCompletionRow::userId).toList());

        Map<Long, KogSample> samples = new HashMap<>();
        for (UserDifficultyCompletionRow row : rows) {
            if (activeUserIds.contains(row.userId())) {
                samples.computeIfAbsent(row.userId(), KogSample::new)
                        .add(standardByGymDifficulty.get(row.gymDifficultyId()), row.completedCount());
            }
        }
        List<KogSample> population = samples.values().stream()
                .filter(KogSample::hasSample)
                .map(KogSample::withRating)
                .toList();
        List<KogStanding> standings = Ranking.rank(population, KogSample::userId, KogSample::rating).stream()
                .map(ranked -> ranked.item().toStanding(ranked.rank()))
                .toList();
        return new KogStandings(true, standings);
    }

    /**
     * KOG 와 Champion 칩이 같은 집계를 쓴다. 따로 캐시해 두면 메인처럼 두 보드가 한 요청에서 모두 캐시 미스여도
     * 집계 쿼리는 한 번이다.
     */
    private DifficultyCompletions completions(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        return rankCacheAdapter.getOrLoad(
                RankCacheAdapter.key(COMPLETIONS, gymId, period, window.startInclusive()),
                DifficultyCompletions.class,
                () -> new DifficultyCompletions(
                        segmentBoardQueryRepository.countCompletionsByUserAndDifficulty(gymId, window)));
    }

    private Map<Long, StandardDifficultyInfo> standardDifficultiesOf(List<UserDifficultyCompletionRow> rows) {
        Set<Long> gymDifficultyIds = rows.stream().map(UserDifficultyCompletionRow::gymDifficultyId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (gymDifficultyIds.isEmpty()) {
            return Map.of();
        }
        return standardDifficultyApi.getStandardDifficulties(gymDifficultyIds).entrySet().stream()
                .filter(entry -> entry.getValue().isPresent())
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().get()));
    }

    private PacePusherStandings computePacePusher(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        List<UserVisitRow> rows = segmentBoardQueryRepository.summarizeVisitsByUser(gymId, window);
        Set<Long> activeUserIds = activeUserIds(rows.stream().map(UserVisitRow::userId).toList());
        List<UserVisitRow> population = rows.stream()
                .filter(row -> activeUserIds.contains(row.userId()))
                .toList();
        Map<Long, BigDecimal> scoreByUser = population.stream().collect(Collectors.toMap(UserVisitRow::userId,
                row -> pacePusherScoreTable.score(period, Math.toIntExact(row.visitDays()), row.completedCount())));
        List<PacePusherStanding> standings = Ranking.rank(population, UserVisitRow::userId,
                        row -> scoreByUser.get(row.userId())).stream()
                .map(ranked -> new PacePusherStanding(ranked.rank(), ranked.item().userId(),
                        scoreByUser.get(ranked.item().userId()),
                        Math.toIntExact(ranked.item().visitDays()), ranked.item().completedCount()))
                .toList();
        return new PacePusherStandings(standings);
    }

    /**
     * 칩은 탈퇴자를 뺀 모집단의 완등으로 정한다 — 탈퇴자만 완등한 난이도를 칩으로 내면 누르자마자 빈 보드다.
     * 축은 확정된 난이도만이다 — 검수 대기 난이도는 검수가 확정될 때 비로소 보드에 들고, 비활성 난이도는 기록이
     * 있어도 축에 없다(USER-008 ④ 홈짐 카드와 같은 축).
     */
    private ChampionAxis computeChampionAxis(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        List<ChampionAxis.Difficulty> difficulties = classificationApi.getConfirmedDifficulties(gymId).stream()
                .map(SegmentStandingsLoader::toAxisDifficulty)
                .sorted(Comparator.comparingInt(ChampionAxis.Difficulty::sortOrder)
                        .thenComparing(ChampionAxis.Difficulty::gymDifficultyId))
                .toList();
        List<UserDifficultyCompletionRow> rows = completions(gymId, period, window).rows();
        Set<Long> activeUserIds = activeUserIds(rows.stream().map(UserDifficultyCompletionRow::userId).toList());
        Set<Long> completedDifficultyIds = rows.stream()
                .filter(row -> row.gymDifficultyId() != null && activeUserIds.contains(row.userId()))
                .map(UserDifficultyCompletionRow::gymDifficultyId)
                .collect(Collectors.toSet());
        List<ChampionAxis.Difficulty> chips = difficulties.stream()
                .filter(difficulty -> completedDifficultyIds.contains(difficulty.gymDifficultyId()))
                .toList();
        return new ChampionAxis(difficulties, chips);
    }

    private static ChampionAxis.Difficulty toAxisDifficulty(GymDifficultyInfo info) {
        return new ChampionAxis.Difficulty(info.gymDifficultyId(), info.naming().type(), info.naming().name(),
                info.naming().hexCode(), info.sortOrder());
    }

    private ChampionStandings computeChampion(Long gymId, ClimbDateWindow window, Long gymDifficultyId) {
        List<UserCompletionRow> rows =
                segmentBoardQueryRepository.countCompletionsByUser(gymId, window, gymDifficultyId);
        Set<Long> activeUserIds = activeUserIds(rows.stream().map(UserCompletionRow::userId).toList());
        List<UserCompletionRow> population = rows.stream()
                .filter(row -> activeUserIds.contains(row.userId()))
                .toList();
        List<ChampionStanding> standings = Ranking.rank(population, UserCompletionRow::userId,
                        row -> BigDecimal.valueOf(row.completedCount())).stream()
                .map(ranked -> new ChampionStanding(ranked.rank(), ranked.item().userId(),
                        BigDecimal.valueOf(ranked.item().completedCount()), ranked.item().lastClimbDate()))
                .toList();
        return new ChampionStandings(standings);
    }

    private Set<Long> activeUserIds(Collection<Long> userIds) {
        Set<Long> distinct = Set.copyOf(userIds);
        if (distinct.isEmpty()) {
            return Set.of();
        }
        return userApi.getActiveUserIds(distinct);
    }

    /**
     * 한 사용자의 KOG 누적. 1항은 상위 200 절단 없이 창 안 표본 전부의 합이다(10.1 ①). 완등 수는 표본이 아닌
     * 완등(미매핑·난이도 미입력)도 센다 — 행의 "완등 n개" 는 이 암장에서 올린 완등 전체다.
     */
    private static final class KogSample {

        private final Long userId;
        private long scoreSum;
        private int sampleCount;
        private long completedCount;
        private StandardDifficultyInfo highest;
        private BigDecimal rating;

        private KogSample(Long userId) {
            this.userId = userId;
        }

        /** @param standard 통합 난이도에 매핑되지 않았거나 난이도 미입력이면 null — 완등 수에만 든다 */
        private void add(StandardDifficultyInfo standard, long count) {
            completedCount += count;
            if (standard == null) {
                return;
            }
            scoreSum += (long) standard.scoreValue() * count;
            sampleCount += Math.toIntExact(count);
            if (highest == null || HIGHER_FIRST.compare(standard, highest) < 0) {
                highest = standard;
            }
        }

        private boolean hasSample() {
            return sampleCount > 0;
        }

        private KogSample withRating() {
            rating = RatingFormula.calculate(scoreSum, sampleCount);
            return this;
        }

        private Long userId() {
            return userId;
        }

        private BigDecimal rating() {
            return rating;
        }

        private KogStanding toStanding(long rank) {
            return new KogStanding(rank, userId, rating, sampleCount, completedCount,
                    highest.standardDifficultyId(), highest.name());
        }
    }

    private static final Comparator<StandardDifficultyInfo> HIGHER_FIRST =
            Comparator.comparingInt(StandardDifficultyInfo::scoreValue).reversed()
                    .thenComparing(StandardDifficultyInfo::standardDifficultyId, Comparator.reverseOrder());
}
