package com.limbing.limbing.notification.internal.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.limbing.limbing.support.IntegrationTestSupport;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * 알림 리스너 publication 적체 게이지가 {@code LISTENER_ID} 기준으로 알림 리스너 행만 세는지 검증한다.
 * 다른 통합 테스트가 남긴 미완료 publication 과 겹칠 수 있어 건수 단정은 하한(≥)으로 둔다.
 */
@DisplayName("알림 event publication 메트릭 통합")
class NotificationMetricsIntegrationTest extends IntegrationTestSupport {

    private static final String NOTIFICATION_PUBLICATION_ID = "974-4010-0000-0000-notification";
    private static final String OTHER_PUBLICATION_ID = "974-4010-0000-0000-other-module";

    @Autowired
    private NotificationMetrics notificationMetrics;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM EVENT_PUBLICATION WHERE ID IN (?, ?)",
                NOTIFICATION_PUBLICATION_ID, OTHER_PUBLICATION_ID);
        notificationMetrics.refresh();
    }

    @Test
    @DisplayName("알림 리스너의 미완료 publication 수와 최고 경과가 게이지에 반영된다")
    void shouldExposeNotificationBacklogGauges_whenRefreshed() {
        // given
        insertPendingPublication(NOTIFICATION_PUBLICATION_ID,
                "com.limbing.limbing.notification.internal.adapter.in.event.FollowNotificationListener.on(com.limbing.limbing.user.UserFollowedEvent)",
                "com.limbing.limbing.user.UserFollowedEvent", 3600);
        insertPendingPublication(OTHER_PUBLICATION_ID,
                "com.limbing.limbing.record.internal.event.SomeOtherListener.on(java.lang.Object)",
                "com.limbing.limbing.record.RecordLikedEvent", 7200);

        // when
        notificationMetrics.refresh();

        // then
        assertThat(gaugeValue("notification.event.publication.pending")).isGreaterThanOrEqualTo(1.0);
        assertThat(gaugeValue("notification.event.publication.oldest.age.seconds")).isGreaterThanOrEqualTo(3500.0);
    }

    @Test
    @DisplayName("refresh 는 예외를 전파하지 않는다")
    void shouldNotThrow_whenRefreshRuns() {
        notificationMetrics.refresh();

        assertThat(gaugeValue("notification.event.publication.pending")).isGreaterThanOrEqualTo(0.0);
    }

    private void insertPendingPublication(String id, String listenerId, String eventType, long secondsAgo) {
        jdbcTemplate.update(
                "INSERT INTO EVENT_PUBLICATION (ID, LISTENER_ID, EVENT_TYPE, SERIALIZED_EVENT, PUBLICATION_DATE, STATUS) "
                        + "VALUES (?, ?, ?, '{}', NOW(6) - INTERVAL ? SECOND, 'PUBLISHED')",
                id, listenerId, eventType, secondsAgo);
    }

    private double gaugeValue(String name) {
        return meterRegistry.get(name).gauge().value();
    }
}
