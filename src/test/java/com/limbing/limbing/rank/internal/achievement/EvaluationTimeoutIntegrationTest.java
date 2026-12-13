package com.limbing.limbing.rank.internal.achievement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.rank.internal.achievement.service.RatingAchievementEvaluator;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotOverwriter;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotSynchronizer;
import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;
import com.limbing.limbing.support.AsyncSideEffectSupport;
import com.limbing.limbing.support.IntegrationTestSupport;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * 다른 트랜잭션이 성취 스냅샷 행을 잠그고 있으면 평가·덮어쓰기가 lock wait(InnoDB 기본 50초)까지 커넥션을 쥐지 않고
 * 트랜잭션 timeout 안에 실패하는지 본다 (RANK-008, 커넥션 풀 고갈 방지).
 *
 * <p>timeout 이 native query 와 JPQL 잠금 조회 양쪽에 걸리는지를 고정한다. 알리지 않는 동기화는 그 실패를 흡수해
 * 호출자(배치·관리자 정정 재계산)를 실패시키지 않아야 한다.
 */
@DisplayName("성취 평가 트랜잭션 timeout 통합 테스트")
class EvaluationTimeoutIntegrationTest extends IntegrationTestSupport {

    private static final long USER_ID = 975_701_001L;
    private static final Duration MARGIN = Duration.ofSeconds(2);

    @Value("${limbing.rank.achievement.evaluation-timeout-seconds}")
    private int timeoutSeconds;

    @Autowired
    private RatingAchievementEvaluator ratingAchievementEvaluator;
    @Autowired
    private RatingSnapshotOverwriter ratingSnapshotOverwriter;
    @Autowired
    private RatingSnapshotSynchronizer ratingSnapshotSynchronizer;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    @Qualifier(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    private Executor rankAchievementExecutor;
    @Autowired
    private MeterRegistry meterRegistry;

    private final CountDownLatch locked = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private CompletableFuture<Void> lockHolder;

    @BeforeEach
    void setUp() throws InterruptedException {
        cleanUp();
        jdbcTemplate.update("INSERT INTO users (user_id, nickname, role, account_status, is_onboarded) "
                + "VALUES (?, ?, 'USER', 'ACTIVE', true)", USER_ID, "성취timeout");
        jdbcTemplate.update("INSERT INTO rank_achievement_snapshots (user_id) VALUES (?)", USER_ID);
        lockHolder = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.queryForList("SELECT user_id FROM rank_achievement_snapshots WHERE user_id = ? FOR UPDATE",
                    USER_ID);
            locked.countDown();
            awaitRelease();
        }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
    }

    @AfterEach
    void tearDown() {
        release.countDown();
        lockHolder.join();
        cleanUp();
    }

    @Test
    @DisplayName("평가는 스냅샷 잠금을 기다리다 timeout 안에 실패한다")
    void shouldFailWithinTimeout_whenEvaluatorWaitsForSnapshotLock() {
        // given
        long startedAt = System.nanoTime();

        // when & then
        assertThatThrownBy(() -> ratingAchievementEvaluator.evaluate(USER_ID)).isInstanceOf(RuntimeException.class);
        assertThat(elapsedSince(startedAt)).isLessThan(limit());
    }

    @Test
    @DisplayName("덮어쓰기는 스냅샷 잠금을 기다리다 timeout 안에 실패한다")
    void shouldFailWithinTimeout_whenOverwriterWaitsForSnapshotLock() {
        // given
        long startedAt = System.nanoTime();

        // when & then
        assertThatThrownBy(() -> ratingSnapshotOverwriter.overwrite(USER_ID)).isInstanceOf(RuntimeException.class);
        assertThat(elapsedSince(startedAt)).isLessThan(limit());
    }

    @Test
    @DisplayName("알리지 않는 동기화는 덮어쓰기 timeout 을 흡수하고 실패 카운터만 올린다")
    void shouldAbsorbOverwriteTimeout_whenSilentSync() {
        // given
        double failedBefore = silentFailures();

        // when
        long startedAt = System.nanoTime();
        ratingSnapshotSynchronizer.syncAll(List.of(USER_ID));

        // then
        assertThat(elapsedSince(startedAt)).isLessThan(limit());
        assertThat(silentFailures()).isEqualTo(failedBefore + 1);
    }

    private Duration limit() {
        return Duration.ofSeconds(timeoutSeconds).plus(MARGIN);
    }

    private static Duration elapsedSince(long startedAtNanos) {
        return Duration.ofNanos(System.nanoTime() - startedAtNanos);
    }

    private double silentFailures() {
        return meterRegistry.get("rank.achievement.silent.failed").counter().count();
    }

    private void awaitRelease() {
        try {
            release.await(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void cleanUp() {
        AsyncSideEffectSupport.cleanupAchievementSideEffects(jdbcTemplate, rankAchievementExecutor, List.of(USER_ID));
        jdbcTemplate.update("DELETE FROM rank_user_ratings WHERE user_id = ?", USER_ID);
        jdbcTemplate.update("DELETE FROM users WHERE user_id = ?", USER_ID);
    }
}
