package com.limbing.limbing.notification.internal.monitoring;

import java.util.concurrent.atomic.AtomicLong;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 알림 리스너로 향하는 event publication 의 <b>처리 밀림·유실</b>을 감시하는 메트릭.
 *
 * <p>알림 이벤트 타입은 발행 모듈(record·user·crew) 루트에 있어 {@code EVENT_TYPE} 으로는 알림 리스너를
 * 골라낼 수 없다. 리스너 FQN 이 {@code ...notification.internal.adapter.in.event.*} 이므로
 * {@code LISTENER_ID LIKE '%.notification.%'} 로 구분한다. 스크래이프마다 DB 를 때리지 않도록
 * {@code @Scheduled} 로 주기 갱신하고 게이지는 값만 읽는다. {@code COMPLETION_DATE IS NULL} 조건은 archive 모드에서도 안전하다.
 *
 * <p>노출 메트릭:
 * <ul>
 *   <li>{@code notification_event_publication_pending} — 미완료(적체+실패) 행 수</li>
 *   <li>{@code notification_event_publication_oldest_age_seconds} — 가장 오래된 미완료의 경과 시간(SLI)</li>
 * </ul>
 */
@Slf4j
@Component
public class NotificationMetrics {

    private static final String NOTIFICATION_LISTENER_LIKE = "%.notification.%";

    private static final String BACKLOG_SQL = """
            SELECT COUNT(*) AS pending,
                   COALESCE(TIMESTAMPDIFF(SECOND, MIN(PUBLICATION_DATE), NOW(6)), 0) AS oldest_age_seconds
            FROM EVENT_PUBLICATION
            WHERE COMPLETION_DATE IS NULL
              AND LISTENER_ID LIKE ?
            """;

    private final JdbcTemplate jdbcTemplate;
    private final AtomicLong pending = new AtomicLong(0);
    private final AtomicLong oldestAgeSeconds = new AtomicLong(0);

    public NotificationMetrics(JdbcTemplate jdbcTemplate, MeterRegistry registry) {
        this.jdbcTemplate = jdbcTemplate;
        registry.gauge("notification.event.publication.pending", pending);
        registry.gauge("notification.event.publication.oldest.age.seconds", oldestAgeSeconds);
    }

    @Scheduled(fixedRateString = "${notification.metrics.refresh-ms:15000}")
    public void refresh() {
        try {
            jdbcTemplate.query(BACKLOG_SQL, rs -> {
                pending.set(rs.getLong("pending"));
                oldestAgeSeconds.set(rs.getLong("oldest_age_seconds"));
            }, NOTIFICATION_LISTENER_LIKE);
        } catch (RuntimeException e) {
            // 메트릭 갱신 실패가 서비스에 영향 주지 않게 흡수한다. 다음 주기에 다시 시도한다.
            log.warn("[notification-metrics] event_publication backlog refresh failed", e);
        }
    }
}
