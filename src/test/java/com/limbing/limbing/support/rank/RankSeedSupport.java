package com.limbing.limbing.support.rank;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;

import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;
import com.limbing.limbing.support.IntegrationTestSupport;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * 랭크 보드(RANK-003/004/005) 통합 테스트가 공유하는 시딩.
 *
 * <p>{@code ProfileCardSeedSupport} 와 같은 raw JDBC 방식이다. 보드는 모집단 조건(영상 유무·완등·통합 난이도
 * 매핑·계정 상태·신체 속성)을 케이스마다 다르게 잡아야 하므로 그 축을 전부 인자로 연다.
 *
 * <p>테스트 DB 는 클래스 사이에 공유된다. 전체 모집단을 세는 값(리더보드 total, 조건 필터 결과)은 다른 테스트가
 * 남긴 행에 흔들릴 수 있으므로, 단정은 시드한 사용자끼리의 상대값이나 포함 여부로 한다. 만든 행은 전부
 * 추적해 {@link AfterEach} 에서 지운다.
 */
public abstract class RankSeedSupport extends IntegrationTestSupport {

    protected static final String CONFIRMED = "CONFIRMED";
    protected static final String INACTIVE = "INACTIVE";
    protected static final String PENDING_REVIEW = "PENDING_REVIEW";
    protected static final ZoneId SEED_USER_ZONE = ZoneId.of("Asia/Seoul");

    @Autowired @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    @Qualifier(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    protected Executor rankAchievementExecutor;

    @Value("${auth.jwt.issuer}")
    private String issuer;

    @Value("${auth.jwt.access-secret}")
    private String accessSecret;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> gymIds = new ArrayList<>();
    private final List<Long> crewIds = new ArrayList<>();
    private final Map<Long, Long> sectorByGym = new HashMap<>();
    private final Map<Long, Long> holdColorByGym = new HashMap<>();

    /** 사용자 신체 속성 (USER-003 ⑲). null 은 미입력이다. */
    public record Attributes(String gender, Integer heightCm, Integer reachCm, Integer birthYear,
            Integer weightKg) {

        public static Attributes none() {
            return new Attributes(null, null, null, null, null);
        }
    }

    @AfterEach
    void cleanUpRankSeed() {
        crewIds.forEach(id -> {
            jdbcTemplate.update("DELETE FROM crew_members WHERE crew_id = ?", id);
            jdbcTemplate.update("DELETE FROM crews WHERE id = ?", id);
        });
        userIds.forEach(id -> {
            jdbcTemplate.update("DELETE FROM user_blocks WHERE blocker_id = ? OR blocked_id = ?", id, id);
            jdbcTemplate.update("DELETE FROM follows WHERE follower_id = ? OR followee_id = ?", id, id);
            jdbcTemplate.update("DELETE FROM records WHERE user_id = ?", id);
        });
        gymIds.forEach(id -> {
            jdbcTemplate.update("DELETE FROM records WHERE gym_id = ?", id);
            jdbcTemplate.update("DELETE FROM gym_hold_colors WHERE gym_id = ?", id);
            jdbcTemplate.update("DELETE FROM gym_difficulties WHERE gym_id = ?", id);
            jdbcTemplate.update("DELETE FROM sectors WHERE gym_id = ?", id);
            jdbcTemplate.update("DELETE FROM climbing_gyms WHERE gym_id = ?", id);
        });
        userIds.forEach(id -> {
            jdbcTemplate.update("DELETE FROM rank_user_ratings WHERE user_id = ?", id);
            jdbcTemplate.update("DELETE FROM user_stats WHERE user_id = ?", id);
            jdbcTemplate.update("DELETE FROM users WHERE user_id = ?", id);
        });
        userIds.clear();
        gymIds.clear();
        crewIds.clear();
        sectorByGym.clear();
        holdColorByGym.clear();
    }

    // --- 사용자 ---------------------------------------------------------------

    /** ACTIVE 사용자. 가시성·모집단 판정이 전부 ACTIVE 를 요구하므로 비워 두지 않는다. */
    protected long insertUser() {
        return insertUser(Attributes.none());
    }

    protected long insertUser(Attributes attributes) {
        long id = insertReturningKey("""
                        INSERT INTO users (nickname, profile_url, role, account_status, is_onboarded, timezone,
                                           gender, height_cm, reach_cm, birth_year, weight_kg)
                        VALUES (?, ?, 'USER', 'ACTIVE', true, ?, ?, ?, ?, ?, ?)
                        """,
                "rank-" + UUID.randomUUID().toString().substring(0, 8), "https://profile/" + UUID.randomUUID(),
                SEED_USER_ZONE.getId(), attributes.gender(), attributes.heightCm(), attributes.reachCm(),
                attributes.birthYear(), attributes.weightKg());
        userIds.add(id);
        return id;
    }

    protected String nicknameOf(long userId) {
        return jdbcTemplate.queryForObject("SELECT nickname FROM users WHERE user_id = ?", String.class, userId);
    }

    protected void setHomeGym(long userId, Long gymId) {
        jdbcTemplate.update("UPDATE users SET home_gym_id = ? WHERE user_id = ?", gymId, userId);
    }

    /** 탈퇴(유예 중). 10.1 ⑥ 에 따라 어느 보드에서도 빠져야 한다. */
    protected void withdraw(long userId) {
        jdbcTemplate.update("UPDATE users SET account_status = 'DELETED', deleted_at = ? WHERE user_id = ?",
                utcTimestamp(Instant.now()), userId);
    }

    /** 레이팅 행. {@code sampleCount = 0} 이면 저표본 게이트 미달(언랭크)이다. */
    protected void insertRating(long userId, String ratingScore, int sampleCount) {
        jdbcTemplate.update("""
                        INSERT INTO rank_user_ratings (user_id, rating_score, rating_sample_count, rating_version)
                        VALUES (?, ?, ?, 0)
                        """,
                userId, ratingScore == null ? null : new BigDecimal(ratingScore), sampleCount);
    }

    /** 레이팅이 아직 산출되지 않은 행. */
    protected void insertUnratedStat(long userId) {
        insertRating(userId, null, 0);
    }

    protected void follow(long followerId, long followeeId) {
        jdbcTemplate.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", followerId, followeeId);
    }

    protected void block(long blockerId, long blockedId) {
        jdbcTemplate.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", blockerId, blockedId);
    }

    // --- 크루 ------------------------------------------------------------------

    /** ACTIVE 크루와 그 리더 멤버. */
    protected long insertCrew(long leaderId) {
        long crewId = insertReturningKey(
                "INSERT INTO crews (name, leader_id, join_type, capacity, status) VALUES (?, ?, 'OPEN', 30, 'ACTIVE')",
                "rank-crew-" + UUID.randomUUID().toString().substring(0, 8), leaderId);
        crewIds.add(crewId);
        insertCrewMember(crewId, leaderId, "LEADER", "ACTIVE");
        return crewId;
    }

    protected void addCrewMember(long crewId, long userId) {
        insertCrewMember(crewId, userId, "MEMBER", "ACTIVE");
    }

    /** 탈퇴(LEFT)·추방(EXPELLED)·대기(PENDING) 멤버. 크루 범위(RANK-004 ③)는 현재 ACTIVE 멤버만 본다. */
    protected void addCrewMember(long crewId, long userId, String status) {
        insertCrewMember(crewId, userId, "MEMBER", status);
    }

    private void insertCrewMember(long crewId, long userId, String role, String status) {
        jdbcTemplate.update(
                "INSERT INTO crew_members (crew_id, user_id, role, status, approved_at) VALUES (?, ?, ?, ?, ?)",
                crewId, userId, role, status, utcTimestamp(Instant.parse("2026-01-01T00:00:00Z")));
    }

    // --- 암장·난이도 -------------------------------------------------------------

    protected long insertGym(boolean active) {
        long id = insertReturningKey("INSERT INTO climbing_gyms (name, is_active) VALUES (?, ?)",
                "rank-gym-" + UUID.randomUUID().toString().substring(0, 8), active);
        gymIds.add(id);
        return id;
    }

    protected String gymNameOf(long gymId) {
        return jdbcTemplate.queryForObject("SELECT name FROM climbing_gyms WHERE gym_id = ?", String.class, gymId);
    }

    /** 통합 난이도에 매핑된 라벨 난이도. {@code standardDifficultyName} 은 V0~V10 같은 시드 이름이다. */
    protected long insertMappedDifficulty(long gymId, String label, int sortOrder, String standardDifficultyName) {
        return insertDifficulty(gymId, label, sortOrder, CONFIRMED, standardDifficultyId(standardDifficultyName));
    }

    /** 통합 난이도 미매핑 난이도. 레이팅 보드(리더보드·톺아보기·KOG)는 이 난이도의 기록을 세지 않는다. */
    protected long insertUnmappedDifficulty(long gymId, String label, int sortOrder) {
        return insertDifficulty(gymId, label, sortOrder, CONFIRMED, null);
    }

    protected long insertDifficulty(long gymId, String label, int sortOrder, String status,
            Long standardDifficultyId) {
        return insertReturningKey("INSERT INTO gym_difficulties (gym_id, standard_difficulty_id, type, label, "
                + "sort_order, status) VALUES (?, ?, 'LABEL', ?, ?, ?)",
                gymId, standardDifficultyId, label, sortOrder, status);
    }

    /** 색 난이도(Champion 칩의 hexCode 검증용). */
    protected long insertColorDifficulty(long gymId, String hexCode, int sortOrder, String status,
            Long standardDifficultyId) {
        return insertReturningKey("INSERT INTO gym_difficulties (gym_id, standard_difficulty_id, type, hex_code, "
                + "sort_order, status) VALUES (?, ?, 'COLOR', ?, ?, ?)",
                gymId, standardDifficultyId, hexCode, sortOrder, status);
    }

    protected Long standardDifficultyId(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT standard_difficulty_id FROM standard_difficulties WHERE name = ?", Long.class, name);
    }

    protected int scoreValueOf(String standardDifficultyName) {
        return jdbcTemplate.queryForObject(
                "SELECT score_value FROM standard_difficulties WHERE name = ?", Integer.class, standardDifficultyName);
    }

    // --- 기록 ------------------------------------------------------------------

    /** 영상 있는 완등. 모든 보드가 세는 기본 기록이다(10.1 ① 대전제). */
    protected long completed(long userId, long gymId, Long gymDifficultyId, LocalDate climbDate) {
        return insertRecord(userId, gymId, gymDifficultyId, climbDate, "SUCCESS", "COMPLETED", videoUrl());
    }

    /** 영상 없는 완등. 어느 보드에서도 세지 않는다. */
    protected long completedWithoutVideo(long userId, long gymId, Long gymDifficultyId, LocalDate climbDate) {
        return insertRecord(userId, gymId, gymDifficultyId, climbDate, "SUCCESS", "COMPLETED", null);
    }

    /** 영상 있는 실패. Pace Pusher 방문 일수에는 들고 완등·레이팅에는 들지 않는다. */
    protected long failed(long userId, long gymId, Long gymDifficultyId, LocalDate climbDate) {
        return insertRecord(userId, gymId, gymDifficultyId, climbDate, "FAIL", "COMPLETED", videoUrl());
    }

    protected long failedWithoutVideo(long userId, long gymId, Long gymDifficultyId, LocalDate climbDate) {
        return insertRecord(userId, gymId, gymDifficultyId, climbDate, "FAIL", "COMPLETED", null);
    }

    /** 후처리 중(PROCESSING 등) 기록처럼 상태를 직접 지정해야 하는 경우. */
    protected long insertRecord(long userId, long gymId, Long gymDifficultyId, LocalDate climbDate,
            String climbResult, String status, String url) {
        return insertReturningKey("""
                        INSERT INTO records (user_id, gym_id, sector_id, gym_difficulty_id, gym_hold_color_id,
                                             url, thumbnail_url, status, climb_result, attempt_count,
                                             climb_date, outdated)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, false)
                        """,
                userId, gymId, sectorOf(gymId), gymDifficultyId, holdColorOf(gymId),
                url, url == null ? null : url + "-thumb", status, climbResult, climbDate);
    }

    protected void softDelete(long recordId) {
        jdbcTemplate.update("UPDATE records SET deleted_at = ? WHERE video_id = ?",
                utcTimestamp(Instant.now()), recordId);
    }

    // --- 날짜 (보드의 오늘은 보는 사람 timezone 기준, convention 10) ----------------------

    /** 시드 사용자는 전원 이 timezone 이다. 이번 달 시드를 다른 시간대로 심으면 매달 1일 새벽에 보드와 어긋난다. */
    protected LocalDate today() {
        return LocalDate.now(SEED_USER_ZONE);
    }

    protected YearMonth thisMonth() {
        return YearMonth.from(today());
    }

    /** 이번 달 안의 날짜. 말일보다 큰 날짜를 요구하면 말일로 접는다. */
    protected LocalDate dayThisMonth(int day) {
        YearMonth month = thisMonth();
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }

    protected LocalDate dayLastMonth(int day) {
        YearMonth month = thisMonth().minusMonths(1);
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }

    // --- 인증 ------------------------------------------------------------------

    protected String bearerToken(long userId) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(String.valueOf(userId))
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(30, ChronoUnit.MINUTES)))
                .claim("userId", userId)
                .claim("role", "USER")
                .claim("onboarded", true)
                .claim("tokenType", "ACCESS")
                .build();
        SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        signedJWT.sign(new MACSigner(accessSecret.getBytes(StandardCharsets.UTF_8)));
        return "Bearer " + signedJWT.serialize();
    }

    // --- 내부 ------------------------------------------------------------------

    private String videoUrl() {
        return "https://video/" + UUID.randomUUID();
    }

    private long sectorOf(long gymId) {
        return sectorByGym.computeIfAbsent(gymId, id ->
                insertReturningKey("INSERT INTO sectors (gym_id, name) VALUES (?, ?)", id, "rank-sector-" + id));
    }

    private long holdColorOf(long gymId) {
        return holdColorByGym.computeIfAbsent(gymId, id -> insertReturningKey(
                "INSERT INTO gym_hold_colors (gym_id, hex_code, sort_order) VALUES (?, '#FF0000', 0)", id));
    }

    /** LAST_INSERT_ID() 는 커넥션에 묶여 있고 JdbcTemplate 은 문장마다 커넥션을 새로 빌릴 수 있어 생성 키로 받는다. */
    private long insertReturningKey(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < args.length; index++) {
                statement.setObject(index + 1, args[index]);
            }
            return statement;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}
