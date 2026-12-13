package com.limbing.limbing.record.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.LocalDate;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;
import com.limbing.limbing.record.internal.domain.ClimbResult;
import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.dto.UploadUrlRequest;
import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.infra.PresignedUrlGenerator;
import com.limbing.limbing.record.internal.infra.PresignedUrlGenerator.PresignedUpload;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.support.AsyncSideEffectSupport;
import com.limbing.limbing.support.IntegrationTestSupport;

@DisplayName("기록 단건 등록 통합 테스트")
class RecordRegistrationIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate CLIMB_DATE = LocalDate.of(2026, 7, 1);

    @Autowired
    private RecordRegistrationService recordRegistrationService;
    @Autowired
    private RecordConfirmService recordConfirmService;
    @Autowired
    private RecordMarkingService recordMarkingService;
    @Autowired
    private RecordRepository recordRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    @Qualifier(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    private Executor rankAchievementExecutor;
    @MockitoBean
    private PresignedUrlGenerator presignedUrlGenerator;

    private long gymId;
    private long otherGymId;
    private long sectorId;
    private long difficultyId;
    private long holdColorId;
    private long userId;

    @BeforeEach
    void seedGymScheme() {
        gymId = insertGym("reg-it-gym");
        otherGymId = insertGym("reg-it-other-gym");
        sectorId = insertSector(gymId, "reg-it-s1");
        difficultyId = insertDifficulty(gymId, "reg-it-d1");
        holdColorId = insertHoldColor(gymId, "#FF0000");
        userId = insertUser("reg-it-uploader");

        given(presignedUrlGenerator.presignPut(any(), any()))
                .willReturn(new PresignedUpload("https://presigned.test/put", 600L));
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM record_processing_outbox WHERE record_id IN "
                + "(SELECT video_id FROM records WHERE gym_id IN (?, ?))", gymId, otherGymId);
        jdbcTemplate.update("DELETE FROM records WHERE gym_id IN (?, ?)", gymId, otherGymId);
        jdbcTemplate.update("DELETE FROM problems WHERE gym_id IN (?, ?)", gymId, otherGymId);
        jdbcTemplate.update("DELETE FROM gym_hold_colors WHERE gym_id IN (?, ?)", gymId, otherGymId);
        jdbcTemplate.update("DELETE FROM gym_difficulties WHERE gym_id IN (?, ?)", gymId, otherGymId);
        jdbcTemplate.update("DELETE FROM sectors WHERE gym_id IN (?, ?)", gymId, otherGymId);
        jdbcTemplate.update("DELETE FROM climbing_gyms WHERE gym_id IN (?, ?)", gymId, otherGymId);
        // 공개 영상 수 이벤트가 user_stats 행을 만들어 두므로 users 보다 먼저 지운다.
        jdbcTemplate.update("DELETE FROM user_stats WHERE user_id = ?", userId);
        // 레이팅 version 증가(USER-003 ⑱ⓐ)가 user_stats 행을 만들어 두므로 users 보다 먼저 지운다.
        jdbcTemplate.update("DELETE FROM user_stats WHERE user_id IN "
                + "(SELECT user_id FROM users WHERE nickname LIKE 'reg-it-%')");
        AsyncSideEffectSupport.cleanupAchievementSideEffects(jdbcTemplate, rankAchievementExecutor,
                jdbcTemplate.queryForList("SELECT user_id FROM users WHERE nickname LIKE 'reg-it-%'", Long.class));
        jdbcTemplate.update("DELETE FROM users WHERE nickname LIKE 'reg-it-%'");
    }

    @Test
    @DisplayName("요청한 암장이 분류가 가리키는 암장과 다르면 등록이 거부된다")
    void shouldRejectRegistration_whenRequestedGymDiffersFromClassification() {
        // given: 분류(홀드 색)는 gymId 소속인데 요청은 다른 암장을 가리킨다
        UploadUrlRequest request = new UploadUrlRequest(otherGymId, sectorId, difficultyId, holdColorId,
                ClimbResult.SUCCESS, CLIMB_DATE, "mp4", "content");

        // when & then
        assertThatThrownBy(() -> recordRegistrationService.createPendingRecordWithUploadUrl(userId, request))
                .isInstanceOf(RecordBusinessException.class)
                .hasMessageContaining("must belong to the requested gym");
        assertThat(recordCountOfGym(gymId)).isZero();
    }

    @Test
    @DisplayName("후처리 완료로 확정한 영상 URL 이 실제로 저장된다")
    void shouldPersistVideoUrl_whenPostProcessingCompletes() {
        // given: 등록 → 확정으로 PROCESSING 까지 올린다. 저장된 값은 아직 업로드 대상 객체 키다
        long recordId = recordRegistrationService.createPendingRecordWithUploadUrl(userId, uploadRequest()).recordId();
        String objectKey = urlOf(recordId);
        assertThat(objectKey).isNotNull();
        recordConfirmService.confirmUpload(userId, recordId);

        // when: 후처리가 원본 URL 을 확정한다 (조회된 엔티티를 변경 → 커밋)
        recordMarkingService.markCompleted(recordId, "https://cdn/video.mp4", "https://cdn/thumb.jpg");

        // then: 변경이 DB 까지 반영된다 — 임베디드 값 내부를 고쳐도 더티 체킹이 걸린다
        assertThat(urlOf(recordId)).isEqualTo("https://cdn/video.mp4").isNotEqualTo(objectKey);

        Record reloaded = recordRepository.findById(recordId).orElseThrow();
        assertThat(reloaded.getVideoUrl()).isEqualTo("https://cdn/video.mp4");
        assertThat(reloaded.getStatus()).isEqualTo(RecordStatus.COMPLETED);
        assertThat(reloaded.isPublished()).isTrue();
    }

    private UploadUrlRequest uploadRequest() {
        return new UploadUrlRequest(gymId, sectorId, difficultyId, holdColorId, ClimbResult.SUCCESS, CLIMB_DATE,
                "mp4", "content");
    }

    private String urlOf(long recordId) {
        return jdbcTemplate.queryForObject("SELECT url FROM records WHERE video_id = ?", String.class, recordId);
    }

    private int recordCountOfGym(long gymId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM records WHERE gym_id = ?", Integer.class, gymId);
    }

    private long insertGym(String name) {
        jdbcTemplate.update("INSERT INTO climbing_gyms (name) VALUES (?)", name);
        return jdbcTemplate.queryForObject(
                "SELECT gym_id FROM climbing_gyms WHERE name = ?", Long.class, name);
    }

    private long insertSector(long gymId, String name) {
        jdbcTemplate.update("INSERT INTO sectors (gym_id, name) VALUES (?, ?)", gymId, name);
        return jdbcTemplate.queryForObject(
                "SELECT sector_id FROM sectors WHERE gym_id = ? AND name = ?", Long.class, gymId, name);
    }

    private long insertDifficulty(long gymId, String name) {
        jdbcTemplate.update("INSERT INTO gym_difficulties (gym_id, type, label) VALUES (?, 'LABEL', ?)", gymId, name);
        return jdbcTemplate.queryForObject(
                "SELECT gym_difficulty_id FROM gym_difficulties WHERE gym_id = ? AND label = ?",
                Long.class, gymId, name);
    }

    private long insertHoldColor(long gymId, String name) {
        jdbcTemplate.update("INSERT INTO gym_hold_colors (gym_id, hex_code) VALUES (?, ?)", gymId, name);
        return jdbcTemplate.queryForObject(
                "SELECT gym_hold_color_id FROM gym_hold_colors WHERE gym_id = ? AND hex_code = ?",
                Long.class, gymId, name);
    }

    private long insertUser(String nickname) {
        jdbcTemplate.update(
                "INSERT INTO users (nickname, role, account_status, is_onboarded) VALUES (?, 'USER', 'ACTIVE', true)",
                nickname);
        return jdbcTemplate.queryForObject(
                "SELECT user_id FROM users WHERE nickname = ?", Long.class, nickname);
    }
}
