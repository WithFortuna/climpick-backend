package com.limbing.limbing.rank.internal.rating;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Statement;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.rank.internal.rating.service.RatingRefreshMode;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshService;
import com.limbing.limbing.rank.internal.rating.service.RatingVersionService;
import com.limbing.limbing.support.IntegrationTestSupport;

/**
 * 레이팅이 실제 기록에서 계산되어 {@code rank_user_ratings} 까지 닿는지 (USER-003 ⑱ⓐ).
 *
 * <p>비동기 트리거의 타이밍에 기대지 않도록 {@code RatingRefreshService} 를 직접 부른다 —
 * 검증 대상은 계산 → gym 환산 → 반영으로 이어지는 사슬이다.
 *
 * <p>레이팅 모집단은 통계와 다르다. 여기서 확인하는 것은 <b>영상 없는 완등</b>과 <b>실패 기록</b>이
 * 제외된다는 점이다 — 통계 지표는 둘 다 센다.
 */
@DisplayName("레이팅 end-to-end")
class RatingEndToEndIntegrationTest extends IntegrationTestSupport {

    private static final long USER_ID = 974_301_001L;
    private static final long GYM_ID = 974_390_001L;
    private static final long SECTOR_ID = 974_390_002L;
    private static final long HOLD_COLOR_ID = 974_390_003L;
    private static final long DIFFICULTY_ID = 974_390_004L;

    private static final long WITH_VIDEO_RECORD_ID = 974_310_001L;
    private static final long NO_VIDEO_RECORD_ID = 974_310_002L;
    private static final long FAILED_ATTEMPT_RECORD_ID = 974_310_003L;
    private static final long OUT_OF_WINDOW_RECORD_ID = 974_310_004L;

    private static final long PROBLEM_ID = 974_390_010L;
    private static final long SECOND_PROBLEM_ID = 974_390_011L;

    /** V69 가 심은 V5 점수. 이 테스트의 기댓값은 여기서 나온다. */
    private static final int V5_SCORE = 715;

    @Autowired
    private RatingRefreshService ratingRefreshService;

    @Autowired
    private RatingVersionService ratingVersionService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanUp();
        jdbcTemplate.update("INSERT INTO users (user_id, nickname, role, account_status, is_onboarded) "
                + "VALUES (?, ?, 'USER', 'ACTIVE', true)", USER_ID, "레이팅E2E");
        jdbcTemplate.update("INSERT INTO climbing_gyms (gym_id, name) VALUES (?, ?)", GYM_ID, "레이팅암장");
        jdbcTemplate.update("INSERT INTO sectors (sector_id, gym_id, name) VALUES (?, ?, ?)",
                SECTOR_ID, GYM_ID, "레이팅섹터");
        jdbcTemplate.update("INSERT INTO gym_hold_colors (gym_hold_color_id, gym_id, hex_code) VALUES (?, ?, ?)",
                HOLD_COLOR_ID, GYM_ID, "#0000FF");
        // type 이 LABEL 이면 label 만, COLOR 면 hex_code 만 채워야 한다 (ck_gym_difficulty_naming, V54).
        jdbcTemplate.update(
                "INSERT INTO gym_difficulties (gym_difficulty_id, gym_id, standard_difficulty_id, type, label, sort_order) "
                        + "VALUES (?, ?, ?, 'LABEL', ?, 0)",
                DIFFICULTY_ID, GYM_ID, standardDifficultyId("V5"), "레이팅난이도");
        // 같은 분류는 세팅 회차(generation)로만 갈린다 — uk_problem_classification_generation (V32).
        insertProblem(PROBLEM_ID, 0);
        insertProblem(SECOND_PROBLEM_ID, 1);
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    @Test
    @DisplayName("영상 있는 완등 한 건이 계산되어 rank_user_ratings 에 저장된다")
    void shouldStoreRating_whenCompletedWithVideoExists() {
        saveRecord(WITH_VIDEO_RECORD_ID, PROBLEM_ID, "SUCCESS", "https://cdn/v1.mp4", LocalDate.now().minusDays(1));

        ratingRefreshService.refresh(USER_ID, RatingRefreshMode.SILENT);

        // (715 + 2000×(1−0.99¹)) ÷ 20 = 735 ÷ 20 = 36.75 → 36.8
        assertThat(ratingScore()).isEqualByComparingTo("36.8");
        assertThat(ratingSampleCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("영상 없는 완등·실패 시도·6개월 밖 기록은 모집단에서 빠진다")
    void shouldExcludeOutOfPopulationRecords_whenCalculating() {
        saveRecord(WITH_VIDEO_RECORD_ID, PROBLEM_ID, "SUCCESS", "https://cdn/v1.mp4", LocalDate.now().minusDays(1));
        saveRecord(NO_VIDEO_RECORD_ID, SECOND_PROBLEM_ID, "SUCCESS", null, LocalDate.now().minusDays(2));
        saveRecord(FAILED_ATTEMPT_RECORD_ID, SECOND_PROBLEM_ID, "FAIL", "https://cdn/v2.mp4",
                LocalDate.now().minusDays(3));
        saveRecord(OUT_OF_WINDOW_RECORD_ID, SECOND_PROBLEM_ID, "SUCCESS", "https://cdn/v3.mp4",
                LocalDate.now().minusMonths(7));

        ratingRefreshService.refresh(USER_ID, RatingRefreshMode.SILENT);

        // 넷 중 영상 있는 최근 완등 하나만 남는다.
        assertThat(ratingSampleCount()).isEqualTo(1);
        assertThat(ratingScore()).isEqualByComparingTo("36.8");
    }

    @Test
    @DisplayName("모집단이 비면 저표본 게이트에 걸려 점수가 비어 있다")
    void shouldLeaveRatingEmpty_whenNoQualifyingRecord() {
        saveRecord(NO_VIDEO_RECORD_ID, PROBLEM_ID, "SUCCESS", null, LocalDate.now().minusDays(1));

        ratingRefreshService.refresh(USER_ID, RatingRefreshMode.SILENT);

        assertThat(ratingScore()).isNull();
        assertThat(ratingSampleCount()).isZero();
    }

    @Test
    @DisplayName("기록이 더 쌓이면 재계산이 새 기록까지 반영한다")
    void shouldReflectNewRecord_whenPopulationGrows() {
        saveRecord(WITH_VIDEO_RECORD_ID, PROBLEM_ID, "SUCCESS", "https://cdn/v1.mp4", LocalDate.now().minusDays(1));
        ratingRefreshService.refresh(USER_ID, RatingRefreshMode.SILENT);
        assertThat(ratingSampleCount()).isEqualTo(1);

        saveRecord(NO_VIDEO_RECORD_ID, SECOND_PROBLEM_ID, "SUCCESS", "https://cdn/v2.mp4",
                LocalDate.now().minusDays(1));
        ratingRefreshService.refresh(USER_ID, RatingRefreshMode.SILENT);

        // (715×2 + 2000×(1−0.99²)) ÷ 20 = (1430 + 39.8) ÷ 20 = 73.49 → 73.5
        assertThat(ratingSampleCount()).isEqualTo(2);
        assertThat(ratingScore()).isEqualByComparingTo("73.5");
    }

    @Test
    @DisplayName("stale 갱신 배치의 대상 조회는 climb_date 인덱스를 탄다")
    void shouldUseClimbDateIndex_whenSelectingStaleUsers() {
        // 인덱스가 안 잡히면 배치가 records 전체를 훑는다. 옵티마이저가 소량 데이터에서 full scan 을
        // 고르지 않도록 FORCE INDEX 없이 실행 계획만 확인한다.
        String plan = jdbcTemplate.queryForObject(
                "EXPLAIN FORMAT=JSON SELECT DISTINCT user_id FROM records "
                        + "WHERE climb_date BETWEEN ? AND ? AND status = 'COMPLETED' AND deleted_at IS NULL "
                        + "AND url IS NOT NULL AND climb_result = 'SUCCESS'",
                String.class, LocalDate.now().minusMonths(7), LocalDate.now().minusMonths(6));

        assertThat(plan).contains("idx_record_climb_date_user");
    }

    @Test
    @DisplayName("레이팅 행이 없으면 반영할 곳이 없어 아무것도 저장되지 않는다")
    void shouldStoreNothing_whenRatingRowMissing() {
        // 실제 쓰기 경로는 version 증가가 행을 만들고 시작하므로 이 상태에 도달하지 않는다.
        // 그 전제가 깨졌을 때 조용히 no-op 인지(예외로 터지지 않는지) 확인한다.
        insertRecord(WITH_VIDEO_RECORD_ID, PROBLEM_ID, "SUCCESS", "https://cdn/v1.mp4", LocalDate.now().minusDays(1));

        ratingRefreshService.refresh(USER_ID, RatingRefreshMode.SILENT);

        assertThat(ratingRowCount()).isZero();
    }

    private Long standardDifficultyId(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT standard_difficulty_id FROM standard_difficulties WHERE name = ?", Long.class, name);
    }

    private void insertProblem(long problemId, int generation) {
        jdbcTemplate.update(
                "INSERT INTO problems (problem_id, gym_id, sector_id, gym_difficulty_id, gym_hold_color_id, generation) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                problemId, GYM_ID, SECTOR_ID, DIFFICULTY_ID, HOLD_COLOR_ID, generation);
    }

    /**
     * 실제 쓰기 경로를 흉내낸다 — 기록을 저장하고 같은 자리에서 레이팅 version 을 올린다.
     * version 증가가 {@code rank_user_ratings} 행을 만들어 두므로 반영 UPDATE 가 닿을 곳이 생긴다.
     */
    private void saveRecord(long recordId, long problemId, String climbResult, String url, LocalDate climbDate) {
        insertRecord(recordId, problemId, climbResult, url, climbDate);
        transactionTemplate.executeWithoutResult(status -> ratingVersionService.bump(USER_ID));
    }

    private void insertRecord(long recordId, long problemId, String climbResult, String url, LocalDate climbDate) {
        jdbcTemplate.update(
                "INSERT INTO records (video_id, user_id, problem_id, gym_id, sector_id, gym_difficulty_id, "
                        + "gym_hold_color_id, status, climb_result, climb_date, url, is_answer_key, views) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, false, 0)",
                recordId, USER_ID, problemId, GYM_ID, SECTOR_ID, DIFFICULTY_ID, HOLD_COLOR_ID,
                climbResult, climbDate, url);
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

    private int ratingRowCount() {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rank_user_ratings WHERE user_id = ?", Integer.class, USER_ID);
        return value == null ? 0 : value;
    }

    private void cleanUp() {
        jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                st.execute("DELETE FROM records WHERE user_id = " + USER_ID);
                st.execute("DELETE FROM problems WHERE gym_id = " + GYM_ID);
                st.execute("DELETE FROM gym_difficulties WHERE gym_id = " + GYM_ID);
                st.execute("DELETE FROM gym_hold_colors WHERE gym_id = " + GYM_ID);
                st.execute("DELETE FROM sectors WHERE gym_id = " + GYM_ID);
                st.execute("DELETE FROM climbing_gyms WHERE gym_id = " + GYM_ID);
                st.execute("DELETE FROM rank_user_ratings WHERE user_id = " + USER_ID);
                st.execute("DELETE FROM users WHERE user_id = " + USER_ID);
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }
}
