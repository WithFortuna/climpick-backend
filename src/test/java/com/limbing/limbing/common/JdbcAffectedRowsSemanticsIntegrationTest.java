package com.limbing.limbing.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.stream.Stream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.limbing.limbing.support.IntegrationTestSupport;

/**
 * 이 프로젝트의 JDBC 연결(Connector/J 기본 = CLIENT_FOUND_ROWS)에서 upsert 문의 반환값이 무엇을 뜻하는지 고정한다.
 *
 * <p>ON DUPLICATE KEY UPDATE 는 "신규 삽입"과 "중복이지만 값이 같아 변경 없음"이 둘 다 1 이라 그대로는 삽입 여부 판정에
 * 쓸 수 없다. 그래서 삽입 여부가 필요한 upsert 는 중복 시 반드시 바뀌는 카운터 컬럼을 올려 삽입 1 / 중복 2 로 가른다
 * (convention.md 9). 드라이버 옵션(useAffectedRows)이나 버전이 바뀌어 이 전제가 깨지면 여기서 먼저 드러난다.
 */
@DisplayName("JDBC affected rows 의미 (found-rows 모드)")
class JdbcAffectedRowsSemanticsIntegrationTest extends IntegrationTestSupport {

    private static final String TABLE = "jdbc_affected_rows_probe";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void createProbeTable() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS " + TABLE
                + " (id BIGINT NOT NULL PRIMARY KEY, val INT NOT NULL, dup INT NOT NULL DEFAULT 0)");
        jdbcTemplate.execute("DELETE FROM " + TABLE);
    }

    @AfterEach
    void dropProbeTable() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS " + TABLE);
    }

    @Test
    @DisplayName("ON DUPLICATE KEY UPDATE 는 신규 삽입도 1, 같은 값으로 중복 삽입해도 1 을 돌려준다")
    void shouldReturnOneForBothInsertAndNoChangeUpdate_whenOnDuplicateKeyUpdate() {
        // given
        String upsert = "INSERT INTO " + TABLE + " (id, val) VALUES (?, ?) ON DUPLICATE KEY UPDATE val = VALUES(val)";

        // when
        int inserted = jdbcTemplate.update(upsert, 1L, 10);
        int unchanged = jdbcTemplate.update(upsert, 1L, 10);
        int changed = jdbcTemplate.update(upsert, 1L, 11);

        // then - 신규 삽입과 무변경 갱신이 구분되지 않는다
        assertThat(inserted).isEqualTo(1);
        assertThat(unchanged).isEqualTo(1);
        assertThat(changed).isEqualTo(2);
    }

    @Test
    @DisplayName("중복 시 반드시 바뀌는 카운터를 올리는 ON DUPLICATE KEY UPDATE 는 삽입 1, 중복 2 로 갈린다")
    void shouldReturnOneThenTwo_whenUpsertBumpsCounterOnDuplicate() {
        // given
        String upsert = "INSERT INTO " + TABLE + " (id, val) VALUES (?, ?) ON DUPLICATE KEY UPDATE dup = dup + 1";

        // when
        int inserted = jdbcTemplate.update(upsert, 1L, 10);
        int duplicateSameValue = jdbcTemplate.update(upsert, 1L, 10);
        int duplicateOtherValue = jdbcTemplate.update(upsert, 1L, 99);

        // then - 값이 같든 다르든 중복은 2 이고, 기존 값은 덮어쓰지 않는다
        assertThat(inserted).isEqualTo(1);
        assertThat(duplicateSameValue).isEqualTo(2);
        assertThat(duplicateOtherValue).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT val FROM " + TABLE + " WHERE id = 1", Integer.class))
                .isEqualTo(10);
        assertThat(jdbcTemplate.queryForObject("SELECT dup FROM " + TABLE + " WHERE id = 1", Integer.class))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("중복 upsert 는 기존 행에 배타 락을 걸어, 같은 행의 두 번째 upsert 는 첫 트랜잭션이 끝날 때까지 기다린다")
    void shouldBlockSecondDuplicateUpsert_whenFirstTransactionHoldsDuplicateRow() throws Exception {
        // given - INSERT IGNORE 였다면 둘 다 공유 락만 잡아 뒤따르는 FOR UPDATE 에서 데드락이 났을 경로다
        jdbcTemplate.update("INSERT INTO " + TABLE + " (id, val) VALUES (?, ?)", 1L, 10);
        String upsert = "INSERT INTO " + TABLE + " (id, val) VALUES (1, 10) ON DUPLICATE KEY UPDATE dup = dup + 1";
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try (Connection first = dataSource.getConnection()) {
            first.setAutoCommit(false);
            try (Statement st = first.createStatement()) {
                assertThat(st.executeUpdate(upsert)).isEqualTo(2);
            }

            // when - 다른 세션이 같은 행을 upsert 한다
            Future<Integer> second = executor.submit(() -> {
                try (Connection con = dataSource.getConnection(); Statement st = con.createStatement()) {
                    return st.executeUpdate(upsert);
                }
            });

            // then - 첫 트랜잭션의 배타 락에 막혀 기다리다가, 커밋되면 2 를 받고 끝난다
            assertThatThrownBy(() -> second.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            first.commit();
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
        assertThat(jdbcTemplate.queryForObject("SELECT dup FROM " + TABLE + " WHERE id = 1", Integer.class))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("INSERT IGNORE 로 중복을 만난 두 세션이 이어서 FOR UPDATE 를 걸면 데드락이 난다 (IGNORE 를 쓰지 않는 이유)")
    void shouldDeadlock_whenTwoSessionsInsertIgnoreDuplicateThenSelectForUpdate() throws Exception {
        // given - 행이 이미 있고, 두 세션이 각각 INSERT IGNORE 로 중복을 만나 공유 락만 쥔 상태
        jdbcTemplate.update("INSERT INTO " + TABLE + " (id, val) VALUES (?, ?)", 1L, 10);
        String insertIgnore = "INSERT IGNORE INTO " + TABLE + " (id, val) VALUES (1, 10)";
        String selectForUpdate = "SELECT val FROM " + TABLE + " WHERE id = 1 FOR UPDATE";
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try (Connection first = dataSource.getConnection(); Connection second = dataSource.getConnection()) {
            first.setAutoCommit(false);
            second.setAutoCommit(false);
            try (Statement st = first.createStatement()) {
                assertThat(st.executeUpdate(insertIgnore)).isZero();
            }
            try (Statement st = second.createStatement()) {
                assertThat(st.executeUpdate(insertIgnore)).isZero();
            }

            // when - 두 세션이 각각 배타 락으로 올리려 하면 서로의 공유 락을 기다리는 순환이 생긴다
            Future<?> firstLock = executor.submit(() -> {
                try (Statement st = first.createStatement()) {
                    st.execute(selectForUpdate);
                    return null;
                }
            });
            Throwable secondFailure = catchThrowable(() -> {
                try (Statement st = second.createStatement()) {
                    st.execute(selectForUpdate);
                }
            });
            Throwable firstFailure = catchThrowable(() -> firstLock.get(30, TimeUnit.SECONDS));

            // then - InnoDB 가 한쪽을 희생시킨다 (MySQL 1213 Deadlock found)
            assertThat(Stream.of(firstFailure, secondFailure).filter(Objects::nonNull).filter(this::isDeadlock))
                    .hasSize(1);
            first.rollback();
            second.rollback();
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean isDeadlock(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getErrorCode() == 1213) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("INSERT IGNORE 는 삽입되면 1, 중복으로 무시되면 0 을 돌려준다")
    void shouldReturnOneThenZero_whenInsertIgnoreHitsDuplicate() {
        // given
        String insertIgnore = "INSERT IGNORE INTO " + TABLE + " (id, val) VALUES (?, ?)";

        // when
        int inserted = jdbcTemplate.update(insertIgnore, 1L, 10);
        int ignoredSameValue = jdbcTemplate.update(insertIgnore, 1L, 10);
        int ignoredOtherValue = jdbcTemplate.update(insertIgnore, 1L, 99);

        // then
        assertThat(inserted).isEqualTo(1);
        assertThat(ignoredSameValue).isZero();
        assertThat(ignoredOtherValue).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT val FROM " + TABLE + " WHERE id = 1", Integer.class))
                .isEqualTo(10);
    }

    @Test
    @DisplayName("순수 UPDATE 도 값이 같으면 0 이 아니라 조건에 걸린 행 수(1)를 돌려준다")
    void shouldReturnMatchedRows_whenUpdateChangesNothing() {
        // given
        jdbcTemplate.update("INSERT INTO " + TABLE + " (id, val) VALUES (?, ?)", 1L, 10);

        // when
        int sameValue = jdbcTemplate.update("UPDATE " + TABLE + " SET val = ? WHERE id = ?", 10, 1L);
        int noMatch = jdbcTemplate.update("UPDATE " + TABLE + " SET val = ? WHERE id = ?", 10, 2L);

        // then
        assertThat(sameValue).isEqualTo(1);
        assertThat(noMatch).isZero();
    }
}
