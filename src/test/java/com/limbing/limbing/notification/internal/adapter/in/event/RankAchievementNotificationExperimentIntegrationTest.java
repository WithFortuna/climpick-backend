package com.limbing.limbing.notification.internal.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.notification.internal.application.port.out.SendPushPort;
import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.RankAchievementsUnlockedEvent;
import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;
import com.limbing.limbing.support.AsyncSideEffectSupport;
import com.limbing.limbing.support.IntegrationTestSupport;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 성취 알림 실험의 control 군은 인앱·푸시를 모두 받지 않고 노출만 남는지, 노출이 평가마다 1행인지 실제 MySQL 위에서 검증한다.
 * treatment(기본 설정 = 실험 꺼짐) 동작은 {@link RankAchievementNotificationIntegrationTest} 가 그대로 덮는다.
 *
 * <p>전원 control(treatment-percent=0) 이 아니면 어느 군인지가 사용자 id 해시에 달려 테스트가 id 에 묶인다.
 */
@TestPropertySource(properties = {
        "limbing.experiment.rank-achievement-notification.enabled=true",
        "limbing.experiment.rank-achievement-notification.treatment-percent=0"
})
@DisplayName("랭크 성취 알림 실험 분기 통합 테스트")
class RankAchievementNotificationExperimentIntegrationTest extends IntegrationTestSupport {

    private static final long USER_ID = 973_209_001L;
    private static final String EXPERIMENT_KEY = "rank_achievement_notification_v1";
    private static final Instant BASE_TIME = Instant.parse("2026-10-21T00:00:00Z");
    private static final Instant EVALUATED_AT = Instant.parse("2026-10-21T03:04:05.123456Z");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String THIS_USERS_PUBLICATIONS = "AND EVENT_TYPE LIKE '%RankAchievementsUnlockedEvent' "
            + "AND LISTENER_ID LIKE '%RankAchievementNotificationListener%' "
            + "AND SERIALIZED_EVENT LIKE '%\"userId\":" + USER_ID + "%'";
    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final Duration SETTLE = Duration.ofSeconds(1);

    @MockitoBean
    private SendPushPort sendPushPort;

    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    @Qualifier(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    private Executor rankAchievementExecutor;

    @BeforeEach
    void setUp() {
        deleteFixtures();
        reset(sendPushPort);
        jdbcTemplate.update("INSERT INTO users (user_id, nickname, role, account_status, is_onboarded) "
                + "VALUES (?, ?, 'USER', 'ACTIVE', true)", USER_ID, "대조군");
        jdbcTemplate.update("INSERT INTO user_devices (user_id, push_token, platform, is_active, last_seen_at) "
                + "VALUES (?, ?, 'IOS', true, ?)", USER_ID, "achv-control-token", Timestamp.from(BASE_TIME));
    }

    @AfterEach
    void tearDown() {
        AsyncSideEffectSupport.cleanupAchievementSideEffects(jdbcTemplate, rankAchievementExecutor, List.of(USER_ID));
        deleteFixtures();
    }

    @Test
    @DisplayName("control 군 사용자는 성취가 나도 인앱 알림·푸시를 받지 않고 control 노출만 남는다")
    void shouldCreateNoNotificationAndNoPush_whenUserInControl() {
        // when
        publishCommitted(achievements("seq1"));

        // then
        await().atMost(WAIT).untilAsserted(() -> {
            assertThat(incompletePublicationsForNotificationListener()).isZero();
            assertThat(exposureVariants()).containsExactly("CONTROL");
        });
        await().during(SETTLE).atMost(WAIT).untilAsserted(() -> {
            assertThat(countNotifications()).isZero();
            then(sendPushPort).should(never()).send(anyList(), anyString(), anyString(), anyMap());
        });
    }

    @Test
    @DisplayName("노출은 실험 키·군·성취 종류·평가 시각·dedup 키를 담은 1행이고, 재발행은 1행 그대로·다음 평가는 새 행이다")
    void shouldRecordSingleExposurePerEvaluation_whenSameEventDeliveredTwice() {
        // given
        RankAchievementsUnlockedEvent event = achievements("seq1");
        publishCommitted(event);
        await().atMost(WAIT).untilAsserted(() -> assertThat(exposureVariants()).hasSize(1));

        // when
        publishCommitted(event);

        // then
        await().atMost(WAIT).untilAsserted(() -> assertThat(incompletePublicationsForNotificationListener()).isZero());
        await().during(SETTLE).atMost(WAIT).untilAsserted(() -> assertThat(exposureVariants()).hasSize(1));
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT experiment_key, variant, attributes, dedup_key FROM experiment_exposures WHERE user_id = ?",
                USER_ID);
        assertThat(row.get("experiment_key")).isEqualTo(EXPERIMENT_KEY);
        assertThat(row.get("variant")).isEqualTo("CONTROL");
        assertThat(MAPPER.readValue(String.valueOf(row.get("attributes")), new TypeReference<Map<String, Object>>() {}))
                .containsEntry("kinds", List.of("TIER_PROMOTED", "PERSONAL_BEST_UPDATED"));
        assertThat(row.get("dedup_key")).isEqualTo(EXPERIMENT_KEY + ":" + USER_ID + ":seq1");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT occurred_at FROM experiment_exposures WHERE user_id = ?", Timestamp.class, USER_ID)
                .toInstant()).isEqualTo(EVALUATED_AT);

        // when: 다음 평가
        publishCommitted(achievements("seq2"));

        // then
        await().atMost(WAIT).untilAsserted(() -> assertThat(exposureVariants()).hasSize(2));
    }

    private RankAchievementsUnlockedEvent achievements(String seq) {
        String occurrenceKey = USER_ID + ":" + seq;
        return new RankAchievementsUnlockedEvent(USER_ID, EVALUATED_AT, List.of(
                new RankAchievement.TierPromoted(occurrenceKey, "SILVER", 3, new BigDecimal("200.0")),
                new RankAchievement.PersonalBestUpdated(occurrenceKey, 7, 9L, "V5", 973_209_555L,
                        LocalDate.of(2026, 10, 20))));
    }

    private void publishCommitted(RankAchievementsUnlockedEvent event) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> eventPublisher.publishEvent(event));
    }

    private long countNotifications() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_user_id = ?", Long.class, USER_ID);
        return count == null ? 0 : count;
    }

    private List<String> exposureVariants() {
        return jdbcTemplate.queryForList(
                "SELECT variant FROM experiment_exposures WHERE user_id = ?", String.class, USER_ID);
    }

    /** 공유 컨테이너에 다른 테스트가 남긴 미완료 publication 이 있어도 흔들리지 않도록 이 사용자의 것만 센다. */
    private long incompletePublicationsForNotificationListener() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM EVENT_PUBLICATION WHERE COMPLETION_DATE IS NULL " + THIS_USERS_PUBLICATIONS,
                Long.class);
        return count == null ? 0 : count;
    }

    private void deleteFixtures() {
        jdbcTemplate.update("DELETE FROM EVENT_PUBLICATION WHERE 1 = 1 " + THIS_USERS_PUBLICATIONS);
        jdbcTemplate.update("DELETE FROM experiment_exposures WHERE user_id = ?", USER_ID);
        jdbcTemplate.update("DELETE FROM notifications WHERE recipient_user_id = ?", USER_ID);
        jdbcTemplate.update("DELETE FROM user_devices WHERE user_id = ?", USER_ID);
        jdbcTemplate.update("DELETE FROM users WHERE user_id = ?", USER_ID);
    }
}
