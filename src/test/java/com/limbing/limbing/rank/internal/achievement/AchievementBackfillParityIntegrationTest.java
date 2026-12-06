package com.limbing.limbing.rank.internal.achievement;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import com.limbing.limbing.rank.internal.achievement.domain.RatingSnapshotState;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotStateReader;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.support.rank.RankSeedSupport;
import com.limbing.limbing.user.Tier;

/**
 * 배포 백필(V110)과 런타임 판독기의 패리티 (RANK-008 AC8, 계획 PL2).
 *
 * <p>둘이 어긋나면 배포 직후 첫 평가가 "백필 값 &lt; 런타임 값" 으로 판정돼 기존 보유자에게 거짓 알림이 나간다.
 *
 * <p>테스트 DB 는 클래스 사이에 공유되므로 다른 테스트가 남긴 레이팅 행이 있을 수 있다. 시드 점수를 그보다 훨씬 높게
 * 잡아 순위 기대값이 흔들리지 않게 한다. V110 는 DB 전체를 적재하므로 스냅샷 테이블은 통째로 비운다.
 */
@DisplayName("성취 스냅샷 백필 패리티 통합 테스트")
class AchievementBackfillParityIntegrationTest extends RankSeedSupport {

    private static final ClassPathResource BACKFILL =
            new ClassPathResource("db/migration/V110__backfill_rank_achievement_snapshots.sql");
    private static final ClassPathResource CELEBRATED_TIER_BACKFILL =
            new ClassPathResource("db/migration/V117__backfill_celebrated_tier.sql");
    private static final int RANKS_BETWEEN_FOURTH_AND_HUNDREDTH = 95;

    @Autowired
    private RatingSnapshotStateReader ratingSnapshotStateReader;
    @Autowired
    private TierResolver tierResolver;

    @AfterEach
    void clearSnapshots() {
        jdbcTemplate.update("DELETE FROM rank_achievement_snapshots");
    }

    @Test
    @DisplayName("백필을 두 번 돌려도 오류가 없고 사용자별 레이팅·순위·PB 가 런타임 판독기와 같다")
    void shouldMatchRuntimeReader_whenBackfillRunsTwice() {
        // given
        long gym = insertGym(true);
        long closedGym = insertGym(false);
        long v3 = insertMappedDifficulty(gym, "V3", 3, "V3");
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        long closedV10 = insertMappedDifficulty(closedGym, "V10", 10, "V10");
        long unmapped = insertUnmappedDifficulty(gym, "빨강", 6);
        long v10 = insertMappedDifficulty(gym, "V10", 10, "V10");

        long suspended = insertUser();
        insertRating(suspended, "900000005.0", 3);
        jdbcTemplate.update("UPDATE users SET account_status = 'SUSPENDED' WHERE user_id = ?", suspended);

        long withdrawn = insertUser();
        insertRating(withdrawn, "900000004.0", 3);
        withdraw(withdrawn);

        long first = insertUser();
        insertRating(first, "900000003.0", 3);
        long tiedA = insertUser();
        insertRating(tiedA, "900000002.0", 3);
        long tiedB = insertUser();
        insertRating(tiedB, "900000002.0", 3);

        long fourth = insertUser();
        insertRating(fourth, "900000001.0", 3);
        completed(fourth, gym, v3, dayLastMonth(10));
        completed(fourth, gym, v5, dayLastMonth(11));
        completed(fourth, closedGym, closedV10, dayLastMonth(12));
        completed(fourth, gym, unmapped, dayLastMonth(13));
        completedWithoutVideo(fourth, gym, v10, dayLastMonth(14));
        failed(fourth, gym, v10, dayLastMonth(15));
        softDelete(completed(fourth, gym, v10, dayLastMonth(16)));
        insertRecord(fourth, gym, v10, dayLastMonth(17), "SUCCESS", "PROCESSING", "https://video/processing");

        for (int index = RANKS_BETWEEN_FOURTH_AND_HUNDREDTH; index >= 1; index--) {
            insertRating(insertUser(), "800000" + String.format("%03d", index) + ".0", 3);
        }
        long hundredth = insertUser();
        insertRating(hundredth, "700000000.0", 3);
        long hundredFirst = insertUser();
        insertRating(hundredFirst, "600000000.0", 3);

        long zeroSample = insertUser();
        insertRating(zeroSample, "5.0", 0);
        completed(zeroSample, gym, v3, today().minusMonths(7));

        long pbOnly = insertUser();
        completed(pbOnly, gym, v5, dayLastMonth(5));

        long unrated = insertUser();
        insertUnratedStat(unrated);

        int v3Score = scoreValueOf("V3");
        int v5Score = scoreValueOf("V5");
        Map<Long, Expected> expected = new LinkedHashMap<>();
        expected.put(suspended, Expected.of("900000005.0", null, null));
        expected.put(withdrawn, Expected.of("900000004.0", null, null));
        expected.put(first, Expected.of("900000003.0", 1L, null));
        expected.put(tiedA, Expected.of("900000002.0", 2L, null));
        expected.put(tiedB, Expected.of("900000002.0", 2L, null));
        expected.put(fourth, Expected.of("900000001.0", 4L, v5Score));
        expected.put(hundredth, Expected.of("700000000.0", 100L, null));
        expected.put(hundredFirst, Expected.of("600000000.0", null, null));
        expected.put(zeroSample, Expected.of(null, null, v3Score));
        expected.put(pbOnly, Expected.of(null, null, v5Score));
        expected.put(unrated, Expected.of(null, null, null));

        // when
        runBackfill();
        runBackfill();

        // then
        List<String> mismatches = new ArrayList<>();
        expected.forEach((userId, want) -> {
            Expected backfilled = snapshotOf(userId);
            Expected runtime = Expected.from(ratingSnapshotStateReader.read(userId));
            if (!want.equals(backfilled) || !want.equals(runtime)) {
                mismatches.add("user " + userId + " expected=" + want + " backfill=" + backfilled
                        + " runtime=" + runtime);
            }
        });
        assertThat(mismatches).isEmpty();
    }

    @Test
    @DisplayName("백필을 다시 돌리면 값은 현재값으로 덮어쓰고 성취 발생 번호는 그대로 둔다")
    void shouldOverwriteValuesAndKeepAchievementSeq_whenBackfillReruns() {
        // given
        long gym = insertGym(true);
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        long me = insertUser();
        insertRating(me, "900000003.0", 3);
        completed(me, gym, v5, dayLastMonth(10));
        runBackfill();
        jdbcTemplate.update("""
                UPDATE rank_achievement_snapshots
                SET achievement_seq = 7, pb_score_value = 0, rating_score = 1.0, leaderboard_rank = NULL
                WHERE user_id = ?
                """, me);

        // when
        runBackfill();

        // then
        assertThat(snapshotOf(me)).isEqualTo(Expected.of("900000003.0", 1L, scoreValueOf("V5")));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT achievement_seq FROM rank_achievement_snapshots WHERE user_id = ?", Long.class, me))
                .isEqualTo(7L);
    }

    /**
     * V117 은 배포 시점 컷(profile.yml)을 상수로 박았고 적용된 뒤에는 checksum 때문에 고칠 수 없다. 컷을 조정하면
     * 이 테스트는 {@code TierResolver} 비교 대신 그 시점의 컷 상수를 기대값으로 고정하는 쪽으로 바꾼다.
     */
    @Test
    @DisplayName("축하한 티어 백필(V117)은 두 번 돌려도 오류가 없고 레이팅 보유자의 값이 런타임 티어 판정과 같으며 언랭크는 비워 둔다")
    void shouldMatchTierResolver_whenCelebratedTierBackfillRunsTwice() {
        // given — 티어 하한 경계(컷 표의 각 티어 III 하한)와 그 직전 값
        Map<Long, String> scoreByUser = new LinkedHashMap<>();
        for (String score : List.of("0.0", "10.0", "199.9", "200.0", "599.9", "600.0", "1499.9", "1500.0",
                "3499.9", "3500.0", "6999.9", "7000.0", "10999.9", "11000.0", "900000000.0")) {
            long user = insertUser();
            insertRating(user, score, 3);
            scoreByUser.put(user, score);
        }
        long zeroSample = insertUser();
        insertRating(zeroSample, "700.0", 0);
        long unrated = insertUser();
        insertUnratedStat(unrated);
        long noRow = insertUser();

        // when
        runScript(CELEBRATED_TIER_BACKFILL);
        runScript(CELEBRATED_TIER_BACKFILL);

        // then
        List<String> mismatches = new ArrayList<>();
        scoreByUser.forEach((userId, score) -> {
            Tier expected = tierResolver.resolve(new BigDecimal(score), 3).tier();
            String backfilled = celebratedTierOf(userId);
            if (!expected.name().equals(backfilled)) {
                mismatches.add("user " + userId + " score=" + score + " expected=" + expected
                        + " backfill=" + backfilled);
            }
        });
        assertThat(mismatches).isEmpty();
        assertThat(celebratedTierOf(zeroSample)).isNull();
        assertThat(celebratedTierOf(unrated)).isNull();
        assertThat(celebratedTierOf(noRow)).isNull();
    }

    @Test
    @DisplayName("축하한 티어 백필은 이미 있는 스냅샷 행의 다른 컬럼을 건드리지 않는다")
    void shouldKeepOtherColumns_whenCelebratedTierBackfillUpdatesExistingRow() {
        // given
        long me = insertUser();
        insertRating(me, "700.0", 3);
        jdbcTemplate.update("""
                INSERT INTO rank_achievement_snapshots (user_id, rating_score, leaderboard_rank, pb_score_value,
                                                        achievement_seq, celebrated_tier)
                VALUES (?, 1.0, 7, 42, 3, 'BRONZE')
                """, me);

        // when
        runScript(CELEBRATED_TIER_BACKFILL);

        // then
        assertThat(celebratedTierOf(me)).isEqualTo("GOLD");
        assertThat(snapshotOf(me)).isEqualTo(Expected.of("1.0", 7L, 42));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT achievement_seq FROM rank_achievement_snapshots WHERE user_id = ?", Long.class, me))
                .isEqualTo(3L);
    }

    private void runBackfill() {
        runScript(BACKFILL);
    }

    private void runScript(ClassPathResource script) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            ScriptUtils.executeSqlScript(connection, script);
            return null;
        });
    }

    /** 행이 없으면 null 이다 — 레이팅 행이 없는 사용자는 백필 대상이 아니다. */
    private String celebratedTierOf(long userId) {
        List<String> rows = jdbcTemplate.query(
                "SELECT celebrated_tier FROM rank_achievement_snapshots WHERE user_id = ?",
                (rs, rowNum) -> rs.getString("celebrated_tier"), userId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Expected snapshotOf(long userId) {
        List<Expected> rows = jdbcTemplate.query("""
                        SELECT rating_score, leaderboard_rank, pb_score_value
                        FROM rank_achievement_snapshots WHERE user_id = ?
                        """,
                (rs, rowNum) -> new Expected(
                        rs.getBigDecimal("rating_score"),
                        rs.getObject("leaderboard_rank", Long.class),
                        rs.getObject("pb_score_value", Integer.class)),
                userId);
        assertThat(rows).as("user %d 의 스냅샷 행", userId).hasSize(1);
        return rows.getFirst();
    }

    /** {@code ratingScore} 는 scale 을 1 로 맞춰 비교한다 — DECIMAL(10,1) 과 런타임 BigDecimal 의 scale 차이를 무시한다. */
    private record Expected(BigDecimal ratingScore, Long leaderboardRank, Integer pbScoreValue) {

        static Expected of(String ratingScore, Long leaderboardRank, Integer pbScoreValue) {
            return new Expected(ratingScore == null ? null : new BigDecimal(ratingScore), leaderboardRank,
                    pbScoreValue);
        }

        Expected {
            ratingScore = ratingScore == null ? null : ratingScore.setScale(1);
        }

        static Expected from(RatingSnapshotState state) {
            return new Expected(state.ratingScore(), state.leaderboardRank(), state.pbScoreValue());
        }
    }
}
