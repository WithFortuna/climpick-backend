package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.gym.DifficultyNaming;
import com.limbing.limbing.rank.RankAchievement.SegmentTop3Entered;
import com.limbing.limbing.rank.RankAchievementsUnlockedEvent;
import com.limbing.limbing.rank.internal.segment.service.SegmentAchievementEvaluator;
import com.limbing.limbing.rank.internal.segment.service.SegmentAchievementScope;
import com.limbing.limbing.rank.internal.segment.service.SegmentBoard;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;
import com.limbing.limbing.record.RecordPublishedEvent;
import com.limbing.limbing.support.AsyncSideEffectSupport;
import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * 세그먼트 보드 TOP3 성취(RANK-008 C) 통합 테스트. 판정 규칙은 평가기를 직접 불러 확인하고, 기록 공개 이벤트 →
 * 비동기 리스너 → 평가 연결과 기간·난이도 선택(PL5)은 이벤트를 커밋해 확인한다.
 *
 * <p>성취 이벤트는 커밋 뒤 알림 모듈이 비동기로 알림 행을 만든다. 알림은 사용자 FK 를 가지므로 상위 클래스가 사용자를
 * 지우기 전에 그 처리가 끝나길 기다렸다가 알림을 먼저 지운다.
 */
@RecordApplicationEvents
@DisplayName("세그먼트 TOP3 성취 통합 테스트")
class SegmentAchievementIntegrationTest extends RankSeedSupport {

    /** 평가기는 Champion 난이도 표기를 받기만 하고 조회하지 않는다. 실제 표기와 맞출 필요는 없다. */
    private static final DifficultyNaming CHAMPION_NAMING = new DifficultyNaming("LABEL", "V3", null);

    private static final Duration WAIT = Duration.ofSeconds(15);
    private static final String STANDINGS_OF_SCOPE = """
            SELECT user_id FROM rank_segment_standings
            WHERE gym_id = ? AND board = ? AND period_type = ? AND period_key = ? AND difficulty_key = ?
              AND in_top3 = true
            """;

    @Autowired
    private SegmentAchievementEvaluator segmentAchievementEvaluator;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<Long> seededUserIds = new ArrayList<>();
    private final List<Long> seededGymIds = new ArrayList<>();

    @AfterEach
    void cleanUpAchievements() {
        AsyncSideEffectSupport.cleanupAchievementSideEffects(jdbcTemplate, rankAchievementExecutor, seededUserIds);
        seededGymIds.forEach(gymId -> {
            jdbcTemplate.update("DELETE FROM rank_segment_standings WHERE gym_id = ?", gymId);
            jdbcTemplate.update("DELETE FROM rank_segment_scope_locks WHERE gym_id = ?", gymId);
        });
        seededUserIds.clear();
        seededGymIds.clear();
    }

    @Test
    @DisplayName("처음 TOP3 에 들면 보드·기간마다 성취 1건과 이벤트 1건이 나오고 플래그가 켜진다")
    void shouldUnlockEveryBoardAndPeriod_whenFirstEnteringTop3() {
        // given
        long gym = gym();
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long me = user();
        completed(me, gym, difficulty, dayThisMonth(1));

        // when
        List<SegmentTop3Entered> unlocked = publish(me, gym, today(), difficulty);

        // then
        assertThat(unlocked)
                .extracting(SegmentTop3Entered::board, SegmentTop3Entered::periodType, SegmentTop3Entered::rank)
                .containsExactly(
                        tuple("KOG", "MONTH", 1L),
                        tuple("KOG", "YEAR", 1L),
                        tuple("PACE_PUSHER", "MONTH", 1L),
                        tuple("PACE_PUSHER", "YEAR", 1L),
                        tuple("CHAMPION", "MONTH", 1L),
                        tuple("CHAMPION", "YEAR", 1L));
        SegmentTop3Entered championMonth = unlocked.get(4);
        assertThat(championMonth.gymId()).isEqualTo(gym);
        assertThat(championMonth.gymName()).isEqualTo(gymNameOf(gym));
        assertThat(championMonth.periodKey()).isEqualTo(thisMonth().toString());
        assertThat(championMonth.gymDifficultyId()).isEqualTo(difficulty);
        assertThat(championMonth.difficultyNamingType()).isEqualTo("LABEL");
        assertThat(championMonth.difficultyName()).isEqualTo("V3");
        assertThat(championMonth.occurrenceKey())
                .isEqualTo(me + ":" + gym + ":C:M:" + thisMonth() + ":" + difficulty + ":1");
        assertThat(unlocked.getFirst().gymDifficultyId()).isNull();
        assertThat(unlocked.getFirst().difficultyName()).isNull();
        assertThat(unlocked.getFirst().occurrenceKey()).isEqualTo(me + ":" + gym + ":K:M:" + thisMonth() + ":0:1");
        assertThat(applicationEvents.stream(RankAchievementsUnlockedEvent.class))
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.userId()).isEqualTo(me);
                    assertThat(event.achievements()).containsExactlyElementsOf(unlocked);
                });
        assertThat(flagged(gym, SegmentBoard.CHAMPION, SegmentPeriod.MONTH, difficulty)).containsExactly(me);
        assertThat(enteredCount(gym, SegmentBoard.KOG, SegmentPeriod.YEAR, 0L, me)).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 TOP3 로 표시된 보드는 같은 평가를 다시 해도 성취도 이벤트도 나오지 않는다")
    void shouldUnlockNothing_whenEvaluatedAgainWhileFlagged() {
        // given
        long gym = gym();
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long me = user();
        completed(me, gym, difficulty, dayThisMonth(1));
        publish(me, gym, today(), difficulty);
        applicationEvents.clear();

        // when
        List<SegmentTop3Entered> unlocked = publish(me, gym, today(), difficulty);

        // then
        assertThat(unlocked).isEmpty();
        assertThat(applicationEvents.stream(RankAchievementsUnlockedEvent.class)).isEmpty();
        assertThat(enteredCount(gym, SegmentBoard.CHAMPION, SegmentPeriod.MONTH, difficulty, me)).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 사용자의 진입으로 밀려난 사용자는 알림 없이 플래그가 꺼지고 다시 들어오면 새 발생 번호로 성취가 나온다")
    void shouldDropSilentlyAndUnlockAgain_whenPushedOutThenReentering() {
        // given
        long gym = gym();
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long first = user();
        long second = user();
        long third = user();
        seedCompletions(first, gym, difficulty, 3);
        seedCompletions(second, gym, difficulty, 2);
        seedCompletions(third, gym, difficulty, 1);
        evaluateChampionMonth(first, gym, difficulty);
        evaluateChampionMonth(second, gym, difficulty);
        evaluateChampionMonth(third, gym, difficulty);
        long newcomer = user();
        seedCompletions(newcomer, gym, difficulty, 4);
        applicationEvents.clear();

        // when
        List<SegmentTop3Entered> pushing = evaluateChampionMonth(newcomer, gym, difficulty);

        // then
        assertThat(pushing).singleElement().satisfies(entered -> assertThat(entered.rank()).isEqualTo(1L));
        assertThat(applicationEvents.stream(RankAchievementsUnlockedEvent.class))
                .extracting(RankAchievementsUnlockedEvent::userId)
                .containsExactly(newcomer);
        assertThat(flagged(gym, SegmentBoard.CHAMPION, SegmentPeriod.MONTH, difficulty))
                .containsExactlyInAnyOrder(newcomer, first, second);

        // when: 밀려났던 사용자가 다시 올라온다
        seedCompletions(third, gym, difficulty, 4);
        List<SegmentTop3Entered> reentering = evaluateChampionMonth(third, gym, difficulty);

        // then
        assertThat(reentering).singleElement().satisfies(entered -> {
            assertThat(entered.rank()).isEqualTo(1L);
            assertThat(entered.occurrenceKey()).endsWith(":2");
        });
        assertThat(enteredCount(gym, SegmentBoard.CHAMPION, SegmentPeriod.MONTH, difficulty, third)).isEqualTo(2);
        assertThat(flagged(gym, SegmentBoard.CHAMPION, SegmentPeriod.MONTH, difficulty))
                .containsExactlyInAnyOrder(third, newcomer, first);
    }

    @Test
    @DisplayName("공동 3위 두 명이 한꺼번에 밀려나면 둘 다 플래그가 꺼진다")
    void shouldDropBothTiedThirds_whenPushedOutTogether() {
        // given
        long gym = gym();
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long first = user();
        long second = user();
        long tiedA = user();
        long tiedB = user();
        seedCompletions(first, gym, difficulty, 5);
        seedCompletions(second, gym, difficulty, 4);
        seedCompletions(tiedA, gym, difficulty, 3);
        seedCompletions(tiedB, gym, difficulty, 3);
        evaluateChampionMonth(first, gym, difficulty);
        evaluateChampionMonth(second, gym, difficulty);
        evaluateChampionMonth(tiedA, gym, difficulty);
        evaluateChampionMonth(tiedB, gym, difficulty);
        long newcomer = user();
        seedCompletions(newcomer, gym, difficulty, 4);

        // when
        List<SegmentTop3Entered> unlocked = evaluateChampionMonth(newcomer, gym, difficulty);

        // then
        assertThat(unlocked).singleElement().satisfies(entered -> assertThat(entered.rank()).isEqualTo(2L));
        assertThat(flagged(gym, SegmentBoard.CHAMPION, SegmentPeriod.MONTH, difficulty))
                .containsExactlyInAnyOrder(first, second, newcomer);
    }

    @Test
    @DisplayName("통합 난이도 미매핑 암장은 KOG 를 판정하지 않는다")
    void shouldSkipKog_whenGymHasNoMappedDifficulty() {
        // given
        long gym = gym();
        long difficulty = insertUnmappedDifficulty(gym, "노랑", 1);
        long me = user();
        completed(me, gym, difficulty, dayThisMonth(1));

        // when
        List<SegmentTop3Entered> unlocked = publish(me, gym, today(), difficulty);

        // then
        assertThat(unlocked).extracting(SegmentTop3Entered::board).doesNotContain("KOG");
        assertThat(flagged(gym, SegmentBoard.KOG, SegmentPeriod.MONTH, 0L)).isEmpty();
    }

    @Test
    @DisplayName("TOP3 가 찬 보드에서 두 사람이 동시에 공개해도 최종 플래그는 순위와 일치하고 교착 없이 끝난다")
    void shouldMatchFlagsToRanks_whenTwoUsersPublishConcurrently() throws Exception {
        // given
        long gym = gym();
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long first = user();
        long second = user();
        long third = user();
        seedCompletions(first, gym, difficulty, 5);
        seedCompletions(second, gym, difficulty, 4);
        seedCompletions(third, gym, difficulty, 1);
        publish(first, gym, today(), difficulty);
        publish(second, gym, today(), difficulty);
        publish(third, gym, today(), difficulty);
        long racerA = user();
        long racerB = user();
        seedCompletions(racerA, gym, difficulty, 2);
        seedCompletions(racerB, gym, difficulty, 2);

        // when
        List<List<SegmentTop3Entered>> results = runConcurrently(
                () -> publish(racerA, gym, today(), difficulty),
                () -> publish(racerB, gym, today(), difficulty));

        // then
        Set<Long> expectedTop3 = Set.of(first, second, racerA, racerB);
        assertThat(flagged(gym, SegmentBoard.CHAMPION, SegmentPeriod.MONTH, difficulty))
                .containsExactlyInAnyOrderElementsOf(expectedTop3);
        assertThat(flagged(gym, SegmentBoard.CHAMPION, SegmentPeriod.YEAR, difficulty))
                .containsExactlyInAnyOrderElementsOf(expectedTop3);
        assertThat(results).allSatisfy(unlocked -> assertThat(unlocked)
                .filteredOn(entered -> entered.board().equals("CHAMPION"))
                .extracting(SegmentTop3Entered::rank)
                .containsExactly(3L, 3L));
    }

    @Test
    @DisplayName("기록 공개 이벤트가 커밋되면 이번 기간의 모든 보드를 평가해 보드·기간마다 TOP3 알림이 1건씩 생긴다")
    void shouldCreateOneNotificationPerBoardAndPeriod_whenRecordPublishedEventCommitted() {
        // given
        long gym = gym();
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long me = user();
        long recordId = completed(me, gym, difficulty, dayThisMonth(1));

        // when
        commit(new RecordPublishedEvent(recordId, me, gym, difficulty, dayThisMonth(1)));

        // then
        await().atMost(WAIT).untilAsserted(() -> assertThat(segmentNotificationCount(me)).isEqualTo(6));
        assertThat(flagged(gym, SegmentBoard.KOG, SegmentPeriod.MONTH, 0L)).containsExactly(me);
        assertThat(flagged(gym, SegmentBoard.CHAMPION, SegmentPeriod.YEAR, difficulty)).containsExactly(me);
    }

    @Test
    @DisplayName("지난달 등반일 기록은 월간 보드를 평가하지 않는다")
    void shouldNotEvaluateMonthlyBoards_whenClimbDateInLastMonth() {
        // given
        long gym = gym();
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long me = user();
        LocalDate lastMonth = dayLastMonth(15);
        long recordId = completed(me, gym, difficulty, lastMonth);

        // when
        commit(new RecordPublishedEvent(recordId, me, gym, difficulty, lastMonth));

        // then
        awaitAchievementListenerDone(recordId);
        assertThat(rowsOf(gym, SegmentPeriod.MONTH)).isZero();
        boolean sameYear = YearMonth.from(lastMonth).getYear() == today().getYear();
        assertThat(rowsOf(gym, SegmentPeriod.YEAR)).isEqualTo(sameYear ? 3 : 0);
    }

    @Test
    @DisplayName("검수 대기 난이도 기록은 Champion 을 평가하지 않는다")
    void shouldNotEvaluateChampion_whenRecordDifficultyPendingReview() {
        // given
        long gym = gym();
        insertMappedDifficulty(gym, "V3", 1, "V3");
        long pending = insertDifficulty(gym, "검수 대기", 2, PENDING_REVIEW, null);
        long me = user();
        long recordId = completed(me, gym, pending, dayThisMonth(1));

        // when
        commit(new RecordPublishedEvent(recordId, me, gym, pending, dayThisMonth(1)));

        // then
        awaitAchievementListenerDone(recordId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rank_segment_scope_locks WHERE gym_id = ? AND board = 'CHAMPION'",
                Integer.class, gym)).isZero();
        assertThat(flagged(gym, SegmentBoard.PACE_PUSHER, SegmentPeriod.MONTH, 0L)).containsExactly(me);
    }

    @Test
    @DisplayName("비활성 암장의 기록은 평가하지 않는다")
    void shouldNotEvaluate_whenGymInactive() {
        // given
        long gym = insertGym(false);
        seededGymIds.add(gym);
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long me = user();
        long recordId = completed(me, gym, difficulty, dayThisMonth(1));

        // when
        commit(new RecordPublishedEvent(recordId, me, gym, difficulty, dayThisMonth(1)));

        // then
        awaitAchievementListenerDone(recordId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rank_segment_scope_locks WHERE gym_id = ?", Integer.class, gym)).isZero();
    }

    // --- 시드 ------------------------------------------------------------------

    private long user() {
        long userId = insertUser();
        seededUserIds.add(userId);
        return userId;
    }

    private long gym() {
        long gymId = insertGym(true);
        seededGymIds.add(gymId);
        return gymId;
    }

    private void seedCompletions(long userId, long gymId, long difficulty, int count) {
        for (int index = 0; index < count; index++) {
            completed(userId, gymId, difficulty, dayThisMonth(1));
        }
    }

    // --- 평가 ------------------------------------------------------------------

    private List<SegmentTop3Entered> publish(long userId, long gymId, LocalDate climbDate, Long difficulty) {
        return segmentAchievementEvaluator.evaluate(userId, gymId, gymNameOf(gymId), CHAMPION_NAMING,
                SegmentAchievementScope.forPublishedRecord(today(), climbDate, difficulty));
    }

    private List<SegmentTop3Entered> evaluateChampionMonth(long userId, long gymId, long difficulty) {
        ClimbDateWindow window = SegmentPeriod.MONTH.toClimbDateWindow(today());
        SegmentAchievementScope scope = new SegmentAchievementScope(SegmentBoard.CHAMPION, SegmentPeriod.MONTH,
                thisMonth().toString(), window, difficulty);
        return segmentAchievementEvaluator.evaluate(userId, gymId, gymNameOf(gymId), CHAMPION_NAMING, List.of(scope));
    }

    @SafeVarargs
    private List<List<SegmentTop3Entered>> runConcurrently(Callable<List<SegmentTop3Entered>>... tasks)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<List<SegmentTop3Entered>>> futures = new ArrayList<>();
            for (Callable<List<SegmentTop3Entered>> task : tasks) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<List<SegmentTop3Entered>> results = new ArrayList<>();
            for (Future<List<SegmentTop3Entered>> future : futures) {
                results.add(future.get(WAIT.toSeconds(), TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private void commit(RecordPublishedEvent event) {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> applicationEventPublisher.publishEvent(event));
    }

    /** 완료된 publication 은 archive 로 옮겨진다(completion-mode: archive). */
    private void awaitAchievementListenerDone(long recordId) {
        await().atMost(WAIT).until(() -> jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM EVENT_PUBLICATION_ARCHIVE
                        WHERE LISTENER_ID LIKE '%RecordPublishedAchievementListener%'
                          AND SERIALIZED_EVENT LIKE CONCAT('%"recordId":', ?, ',%')
                        """, Integer.class, recordId) == 1);
    }

    // --- 조회 ------------------------------------------------------------------

    private Set<Long> flagged(long gymId, SegmentBoard board, SegmentPeriod period, long difficultyKey) {
        String periodKey = SegmentAchievementScope.periodKeyOf(period, today());
        return new HashSet<>(jdbcTemplate.queryForList(STANDINGS_OF_SCOPE, Long.class, gymId, board.name(),
                period.name(), periodKey, difficultyKey));
    }

    private Integer enteredCount(long gymId, SegmentBoard board, SegmentPeriod period, long difficultyKey,
            long userId) {
        return jdbcTemplate.queryForObject("""
                        SELECT entered_count FROM rank_segment_standings
                        WHERE gym_id = ? AND board = ? AND period_type = ? AND period_key = ? AND difficulty_key = ?
                          AND user_id = ?
                        """, Integer.class, gymId, board.name(), period.name(),
                SegmentAchievementScope.periodKeyOf(period, today()), difficultyKey, userId);
    }

    private int rowsOf(long gymId, SegmentPeriod period) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rank_segment_standings WHERE gym_id = ? AND period_type = ?",
                Integer.class, gymId, period.name());
    }

    private int segmentNotificationCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_user_id = ? AND type = 'SEGMENT_TOP3_ENTERED'",
                Integer.class, userId);
    }
}
