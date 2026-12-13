package com.limbing.limbing.rank.internal.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.willThrow;

import java.sql.Statement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.rank.internal.rating.service.RatingVersionService;
import com.limbing.limbing.record.RatingPopulationChangedEvent;
import com.limbing.limbing.support.IntegrationTestSupport;

/**
 * 레이팅 version 증가가 모집단을 바꾼 쓰기 트랜잭션과 원자적인지 (USER-003 ⑱ⓐ).
 *
 * <p>record 는 rank 를 모르므로 version 증가를 직접 호출하지 않고 이벤트로 알린다. rank 가 그 이벤트를 발행
 * 트랜잭션 안에서 동기로 받아야 롤백이 함께 되돌아가고, rank 쪽 실패도 쓰기를 되돌린다. 쓰기는 {@code users}
 * 행 삽입으로 대신한다 — 검증 대상은 기록 저장이 아니라 트랜잭션 경계다.
 */
@DisplayName("레이팅 version 증가 트랜잭션 경계 통합")
class RatingVersionBumpTransactionIntegrationTest extends IntegrationTestSupport {

    private static final long USER_ID = 974_501_001L;

    @MockitoSpyBean
    private RatingVersionService ratingVersionService;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanUp();
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    @Test
    @DisplayName("쓰기 트랜잭션이 커밋되면 같은 트랜잭션에서 version 이 올라가 있다")
    void shouldBumpVersion_whenWritingTransactionCommits() {
        // when
        transactionTemplate.executeWithoutResult(status -> {
            insertUser();
            eventPublisher.publishEvent(new RatingPopulationChangedEvent(USER_ID));
        });

        // then
        assertThat(userCount()).isEqualTo(1);
        assertThat(ratingVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("쓰기 트랜잭션이 롤백되면 version 증가도 함께 되돌아간다")
    void shouldRollBackVersion_whenWritingTransactionRollsBack() {
        // when
        transactionTemplate.executeWithoutResult(status -> {
            insertUser();
            eventPublisher.publishEvent(new RatingPopulationChangedEvent(USER_ID));
            status.setRollbackOnly();
        });

        // then
        assertThat(userCount()).isZero();
        assertThat(ratingRowCount()).isZero();
    }

    @Test
    @DisplayName("version 증가가 실패하면 예외가 발행자에게 전파되어 쓰기도 되돌아간다")
    void shouldRollBackWrite_whenVersionBumpFails() {
        // given - 스파이를 트랜잭션 프록시가 감싸고 있어, 프록시를 거치면 스텁 설정 호출이 MANDATORY 검사에 먼저 걸린다
        RatingVersionService spy = AopTestUtils.getUltimateTargetObject(ratingVersionService);
        willThrow(new IllegalStateException("bump failed")).given(spy).bump(anyLong());

        // when & then
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            insertUser();
            eventPublisher.publishEvent(new RatingPopulationChangedEvent(USER_ID));
        })).isInstanceOf(IllegalStateException.class).hasMessage("bump failed");
        assertThat(userCount()).isZero();
        assertThat(ratingRowCount()).isZero();
    }

    private void insertUser() {
        jdbcTemplate.update("INSERT INTO users (user_id, nickname, role, account_status, is_onboarded) "
                + "VALUES (?, ?, 'USER', 'ACTIVE', true)", USER_ID, "경계확인");
    }

    private int userCount() {
        Integer value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE user_id = ?", Integer.class,
                USER_ID);
        return value == null ? 0 : value;
    }

    private int ratingRowCount() {
        Integer value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rank_user_ratings WHERE user_id = ?",
                Integer.class, USER_ID);
        return value == null ? 0 : value;
    }

    private long ratingVersion() {
        Long value = jdbcTemplate.queryForObject("SELECT rating_version FROM rank_user_ratings WHERE user_id = ?",
                Long.class, USER_ID);
        return value == null ? 0 : value;
    }

    private void cleanUp() {
        jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                st.execute("DELETE FROM rank_user_ratings WHERE user_id = " + USER_ID);
                st.execute("DELETE FROM user_stats WHERE user_id = " + USER_ID);
                st.execute("DELETE FROM users WHERE user_id = " + USER_ID);
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }
}
