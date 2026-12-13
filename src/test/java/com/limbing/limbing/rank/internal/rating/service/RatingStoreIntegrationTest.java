package com.limbing.limbing.rank.internal.rating.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.support.IntegrationTestSupport;
import com.limbing.limbing.user.UserRatingInfo;

/**
 * 레이팅 저장의 낙관적 잠금 (USER-003 ⑱ⓐ).
 *
 * <p>레이팅은 카운트와 달리 절대값 대입이라 <b>나중에 도착한 낡은 계산이 최신 값을 덮어쓴다.</b>
 * 재계산 풀이 여러 스레드라 같은 사용자의 계산이 실제로 겹치므로 version 비교가 그 역전을 막는다.
 */
@DisplayName("rank_user_ratings 레이팅 저장 통합")
class RatingStoreIntegrationTest extends IntegrationTestSupport {

    private static final long USER_ID = 974_201_001L;
    private static final long MISSING_USER_ID = 974_201_002L;

    @Autowired
    private RatingVersionService ratingVersionService;

    @Autowired
    private RatingApplier ratingApplier;

    @Autowired
    private UserRatingQueryService userRatingQueryService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanUp();
        jdbcTemplate.update("INSERT INTO users (user_id, nickname, role, account_status, is_onboarded) "
                + "VALUES (?, ?, 'USER', 'ACTIVE', true)", USER_ID, "레이팅올리는사람");
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    @Test
    @DisplayName("행이 없는 유저도 version 을 올리면 행이 생기고 1 부터 증가한다")
    void shouldCreateRowAndStartAtOne_whenBumpingVersionOfUserWithoutRow() {
        // given
        assertThat(currentVersion()).isZero();

        // when
        bump();

        // then
        assertThat(currentVersion()).isEqualTo(1);
        bump();
        bump();
        assertThat(currentVersion()).isEqualTo(3);
    }

    @Test
    @DisplayName("쓰기 트랜잭션 밖에서 version 을 올리면 거부한다")
    void shouldRejectBump_whenCalledOutsideTransaction() {
        // when & then
        assertThatThrownBy(() -> ratingVersionService.bump(USER_ID))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(currentVersion()).isZero();
    }

    @Test
    @DisplayName("행이 없는 유저의 현재 version 은 0 이다")
    void shouldReturnZero_whenUserHasNoRatingRow() {
        assertThat(ratingVersionService.currentVersion(MISSING_USER_ID)).isZero();
    }

    @Test
    @DisplayName("계산 시작 시점의 version 이 그대로면 레이팅을 반영한다")
    void shouldApplyRating_whenVersionUnchanged() {
        // given
        bump();
        long version = currentVersion();

        // when
        ratingApplier.apply(USER_ID, rating("428.6", 137, List.of()), version);

        // then
        assertThat(ratingScore()).isEqualByComparingTo("428.6");
        assertThat(ratingSampleCount()).isEqualTo(137);
    }

    @Test
    @DisplayName("미매핑 암장 ID 목록은 JSON 으로 저장되고 같은 목록으로 읽힌다")
    void shouldStoreAndReadUnmappedGymIds_whenApplyingRating() {
        // given
        bump();
        long version = currentVersion();

        // when
        ratingApplier.apply(USER_ID, UserRating.unavailable(List.of(20L, 30L)), version);

        // then
        UserRatingInfo rating = userRatingQueryService.getRating(USER_ID);
        assertThat(rating.unmappedGymIds()).containsExactly(20L, 30L);
        assertThat(rating.hasUnmappedRecords()).isTrue();
    }

    @Test
    @DisplayName("미매핑 암장이 없으면 NULL 로 저장되고 빈 목록으로 읽힌다")
    void shouldReadEmptyList_whenNoUnmappedGym() {
        // given
        bump();
        long version = currentVersion();
        ratingApplier.apply(USER_ID, UserRating.unavailable(List.of(20L)), version);

        // when
        ratingApplier.apply(USER_ID, rating("428.6", 137, List.of()), version);

        // then
        assertThat(jdbcTemplate.queryForObject(
                "SELECT unmapped_gym_ids FROM rank_user_ratings WHERE user_id = ?", String.class, USER_ID)).isNull();
        UserRatingInfo rating = userRatingQueryService.getRating(USER_ID);
        assertThat(rating.unmappedGymIds()).isEmpty();
        assertThat(rating.hasUnmappedRecords()).isFalse();
    }

    @Test
    @DisplayName("느린 계산이 나중에 도착해도 낡은 version 이면 최신 값을 덮어쓰지 않는다")
    void shouldDiscardStaleResult_whenVersionAdvancedDuringCalculation() {
        // given - 스레드1 이 version 1 로 계산을 시작한 사이 기록이 하나 더 저장돼 version 이 2 가 됐다
        bump();
        long staleVersion = currentVersion();
        bump();
        long freshVersion = currentVersion();

        // when - 빠른 스레드2 가 먼저 반영하고, 느린 스레드1 이 뒤늦게 도착한다
        ratingApplier.apply(USER_ID, rating("530.0", 20, List.of()), freshVersion);
        ratingApplier.apply(USER_ID, rating("500.0", 19, List.of()), staleVersion);

        // then - 낡은 500.0 이 최신 530.0 을 덮지 않는다
        assertThat(ratingScore()).isEqualByComparingTo("530.0");
        assertThat(ratingSampleCount()).isEqualTo(20);
    }

    @Test
    @DisplayName("레이팅 행이 없으면 반영은 예외 없이 아무것도 하지 않는다")
    void shouldDoNothing_whenRatingRowDoesNotExist() {
        // when
        ratingApplier.apply(USER_ID, rating("428.6", 137, List.of()), 0);

        // then
        assertThat(rowCount()).isZero();
    }

    private void bump() {
        transactionTemplate.executeWithoutResult(status -> ratingVersionService.bump(USER_ID));
    }

    private long currentVersion() {
        return ratingVersionService.currentVersion(USER_ID);
    }

    private static UserRating rating(String score, int sampleCount, List<Long> unmappedGymIds) {
        return new UserRating(new BigDecimal(score), sampleCount, sampleCount, unmappedGymIds);
    }

    private BigDecimal ratingScore() {
        return jdbcTemplate.queryForObject(
                "SELECT rating_score FROM rank_user_ratings WHERE user_id = ?", BigDecimal.class, USER_ID);
    }

    private int ratingSampleCount() {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT rating_sample_count FROM rank_user_ratings WHERE user_id = ?", Integer.class, USER_ID);
        return value == null ? 0 : value;
    }

    private int rowCount() {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rank_user_ratings WHERE user_id = ?", Integer.class, USER_ID);
        return value == null ? 0 : value;
    }

    private void cleanUp() {
        jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                st.execute("DELETE FROM rank_user_ratings WHERE user_id IN (" + USER_ID + ", " + MISSING_USER_ID + ")");
                st.execute("DELETE FROM users WHERE user_id IN (" + USER_ID + ", " + MISSING_USER_ID + ")");
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }
}
