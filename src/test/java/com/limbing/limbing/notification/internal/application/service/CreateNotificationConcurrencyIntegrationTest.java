package com.limbing.limbing.notification.internal.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.notification.internal.application.dto.NotificationCommand;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;
import com.limbing.limbing.support.IntegrationTestSupport;

/**
 * 같은 이벤트가 두 스레드에서 동시에 처리될 때(Modulith 재발행과 원 처리가 겹치는 경우) 알림 생성이 예외 없이
 * 한쪽만 present, 다른 쪽은 empty 로 끝나는지 실제 MySQL 유니크 제약 위에서 검증한다.
 *
 * <p>테스트 트랜잭션으로 감싸면 스레드 간 커밋 경계가 사라지므로 의도적으로 @Transactional 을 붙이지 않는다.
 */
@DisplayName("알림 생성 동시성 통합 테스트")
class CreateNotificationConcurrencyIntegrationTest extends IntegrationTestSupport {

    private static final long RECIPIENT_ID = 973_202_001L;
    private static final long ACTOR_ID = 973_202_002L;
    private static final String DEDUP_KEY = "RECORD_LIKED:973202";

    @Autowired
    private CreateNotificationService createNotificationService;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seedUsers() {
        cleanUp();
        insertActiveUser(RECIPIENT_ID, "동시성수신자");
        insertActiveUser(ACTOR_ID, "동시성행위자");
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    @Test
    @DisplayName("같은 dedup 키로 두 스레드가 동시에 생성하면 예외 없이 한쪽만 present 이고 행은 1건이다")
    void shouldCreateExactlyOneWithoutException_whenSameCommandCreatedConcurrently() throws Exception {
        // given
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);
        List<Optional<Notification>> results = new CopyOnWriteArrayList<>();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();

        // when
        for (int i = 0; i < 2; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    results.add(createNotificationService.create(command()));
                } catch (Throwable t) {
                    unexpected.add(t);
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        assertThat(doneLatch.await(30, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();

        // then
        assertThat(unexpected).isEmpty();
        assertThat(results).hasSize(2);
        assertThat(results).filteredOn(Optional::isPresent).hasSize(1);
        assertThat(results).filteredOn(Optional::isEmpty).hasSize(1);
        assertThat(countNotifications()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 트랜잭션이 아직 커밋하지 않은 같은 dedup 키를 잡고 있어도, 커밋된 뒤 두 번째 생성은 예외 없이 empty 로 끝난다")
    void shouldReturnEmptyWithoutException_whenUncommittedInsertWithSameDedupKeyCommitsFirst() throws Exception {
        // given: 스레드 A 가 삽입만 하고 커밋을 보류한다 — 스레드 B 의 선검사는 이 행을 볼 수 없어 INSERT 로 진입한다
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch insertedLatch = new CountDownLatch(1);
        CountDownLatch commitLatch = new CountDownLatch(1);
        Future<Optional<Notification>> first = executor.submit(() -> transactionTemplate.execute(status -> {
            Optional<Notification> created = createNotificationService.create(command());
            insertedLatch.countDown();
            awaitQuietly(commitLatch);
            return created;
        }));
        assertThat(insertedLatch.await(10, TimeUnit.SECONDS)).isTrue();

        // when: B 는 A 의 유니크 인덱스 락을 기다리다가 A 가 커밋하면 중복으로 판정된다
        Future<Optional<Notification>> second = executor.submit(() -> createNotificationService.create(command()));
        Thread.sleep(500);
        commitLatch.countDown();

        // then
        assertThat(first.get(10, TimeUnit.SECONDS)).isPresent();
        assertThat(second.get(30, TimeUnit.SECONDS)).isEmpty();
        executor.shutdown();
        assertThat(countNotifications()).isEqualTo(1);
    }

    private NotificationCommand command() {
        return new NotificationCommand(RECIPIENT_ID, ACTOR_ID, NotificationType.RECORD_LIKED, 55L, null, null, DEDUP_KEY);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private long countNotifications() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE dedup_key = ?", Long.class, DEDUP_KEY);
        return count == null ? 0 : count;
    }

    private void insertActiveUser(long userId, String nickname) {
        jdbcTemplate.update(
                "INSERT INTO users (user_id, nickname, role, account_status, is_onboarded) "
                        + "VALUES (?, ?, 'USER', 'ACTIVE', true)",
                userId, nickname);
    }

    private void cleanUp() {
        jdbcTemplate.update("DELETE FROM notifications WHERE dedup_key = ?", DEDUP_KEY);
        jdbcTemplate.update("DELETE FROM users WHERE user_id IN (?, ?)", RECIPIENT_ID, ACTOR_ID);
    }
}
