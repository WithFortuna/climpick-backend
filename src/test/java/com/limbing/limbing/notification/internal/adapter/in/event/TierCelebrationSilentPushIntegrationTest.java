package com.limbing.limbing.notification.internal.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;

import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.notification.internal.application.port.out.PushSendResult;
import com.limbing.limbing.notification.internal.application.port.out.SendSilentPushPort;
import com.limbing.limbing.rank.TierCelebrationPendingEvent;
import com.limbing.limbing.support.IntegrationTestSupport;
import com.limbing.limbing.user.Tier;

/**
 * 승급 연출 pending 이벤트 → 데이터 전용 메시지 (RANK-009). SendSilentPushPort 만 mock 으로 바꿔 호출을 본다.
 *
 * <p>알림 설정을 전부 끈 사용자에게도 가야 한다 — 이 메시지는 알림이 아니라 앱을 깨우는 신호다.
 */
@DisplayName("승급 연출 무음 메시지 통합 테스트")
class TierCelebrationSilentPushIntegrationTest extends IntegrationTestSupport {

    private static final long USER_ID = 973_209_001L;
    private static final String IOS_TOKEN = "celebration-ios-token";
    private static final String ANDROID_TOKEN = "celebration-android-token";
    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final Duration SETTLE = Duration.ofSeconds(1);

    @MockitoBean
    private SendSilentPushPort sendSilentPushPort;

    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanUp();
        reset(sendSilentPushPort);
        given(sendSilentPushPort.sendData(anyList(), anyMap())).willReturn(PushSendResult.none());
        jdbcTemplate.update("INSERT INTO users (user_id, nickname, role, account_status, is_onboarded) "
                + "VALUES (?, ?, 'USER', 'ACTIVE', true)", USER_ID, "승급러");
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    @Test
    @DisplayName("푸시·성취 알림을 꺼 둔 사용자의 모든 활성 기기에 TIER_CELEBRATION_PENDING 데이터 메시지를 보내고 알림 행은 만들지 않는다")
    void shouldSendDataMessageToAllActiveDevicesIgnoringSettings_whenPending() {
        // given
        insertDevice(IOS_TOKEN, "IOS", true);
        insertDevice(ANDROID_TOKEN, "ANDROID", true);
        insertDevice("celebration-stale-token", "IOS", false);
        insertSettings(false, false);

        // when
        publish(new TierCelebrationPendingEvent(USER_ID, Tier.GOLD));

        // then
        await().atMost(WAIT).untilAsserted(() -> then(sendSilentPushPort).should()
                .sendData(List.of(IOS_TOKEN, ANDROID_TOKEN), Map.of("type", "TIER_CELEBRATION_PENDING")));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_user_id = ?", Long.class, USER_ID)).isZero();
    }

    @Test
    @DisplayName("활성 기기가 없으면 보내지 않는다")
    void shouldNotSend_whenNoActiveDevice() throws InterruptedException {
        // given
        insertDevice("celebration-stale-token", "IOS", false);

        // when
        publish(new TierCelebrationPendingEvent(USER_ID, Tier.GOLD));

        // then
        Thread.sleep(SETTLE.toMillis());
        then(sendSilentPushPort).should(never()).sendData(anyList(), anyMap());
    }

    @Test
    @DisplayName("무효로 돌아온 토큰은 비활성화한다")
    void shouldDeactivateInvalidToken_whenSendReportsIt() {
        // given
        insertDevice(IOS_TOKEN, "IOS", true);
        given(sendSilentPushPort.sendData(anyList(), anyMap())).willReturn(new PushSendResult(List.of(IOS_TOKEN)));

        // when
        publish(new TierCelebrationPendingEvent(USER_ID, Tier.SILVER));

        // then
        await().atMost(WAIT).untilAsserted(() -> assertThat(jdbcTemplate.queryForObject(
                "SELECT is_active FROM user_devices WHERE push_token = ?", Boolean.class, IOS_TOKEN)).isFalse());
    }

    private void publish(TierCelebrationPendingEvent event) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> eventPublisher.publishEvent(event));
    }

    private void insertDevice(String token, String platform, boolean active) {
        jdbcTemplate.update("INSERT INTO user_devices (user_id, push_token, platform, is_active, last_seen_at) "
                + "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP(6))", USER_ID, token, platform, active);
    }

    private void insertSettings(boolean pushEnabled, boolean achievementEnabled) {
        jdbcTemplate.update("INSERT INTO notification_settings (user_id, push_enabled, like_enabled, comment_enabled, "
                + "follow_enabled, crew_enabled, achievement_enabled) VALUES (?, ?, true, true, true, true, ?)",
                USER_ID, pushEnabled, achievementEnabled);
    }

    /** 비동기 리스너가 아직 쓰고 있을 수 있는 행까지 지우므로 FK 검사를 끄고 한 커넥션에서 정리한다. */
    private void cleanUp() {
        jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                st.execute("DELETE FROM notifications WHERE recipient_user_id = " + USER_ID);
                st.execute("DELETE FROM notification_settings WHERE user_id = " + USER_ID);
                st.execute("DELETE FROM user_devices WHERE user_id = " + USER_ID);
                st.execute("DELETE FROM EVENT_PUBLICATION WHERE EVENT_TYPE LIKE '%TierCelebrationPendingEvent'");
                st.execute("DELETE FROM users WHERE user_id = " + USER_ID);
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }
}
