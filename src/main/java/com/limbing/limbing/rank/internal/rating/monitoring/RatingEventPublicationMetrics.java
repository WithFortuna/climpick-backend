package com.limbing.limbing.rank.internal.rating.monitoring;

import java.util.concurrent.atomic.AtomicLong;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.RatingPopulationChangedEvent;
import com.limbing.limbing.record.RatingScoreChangedEvent;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 레이팅 재계산 이벤트의 <b>처리 밀림·유실</b>을 감시하는 메트릭.
 * <p>이벤트 타입은 클래스에서 얻은 FQN 과 정확히 비교한다 — 패키지 패턴으로 잡으면 이벤트를 옮길 때
 * 조용히 0 건이 된다. 스크래이프마다 DB 를 때리지 않도록 {@code @Scheduled} 로 주기 갱신하고
 * 게이지는 값만 읽는다. {@code completion_date IS NULL} 조건은 archive 모드에서도 안전하다.
 *
 * <p>노출 메트릭:
 * <ul>
 *   <li>{@code rating_event_publication_pending} — 미완료(적체+실패) 행 수</li>
 *   <li>{@code rating_event_publication_oldest_age_seconds} — 가장 오래된 미완료의 경과 시간(SLI)</li>
 * </ul>
 */
@Slf4j
@Component
public class RatingEventPublicationMetrics {


    private static final String BACKLOG_SQL = """
            SELECT COUNT(*) AS pending,
                   COALESCE(TIMESTAMPDIFF(SECOND, MIN(PUBLICATION_DATE), NOW(6)), 0) AS oldest_age_seconds
            FROM EVENT_PUBLICATION
            WHERE COMPLETION_DATE IS NULL
              AND EVENT_TYPE IN (?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;
    private final AtomicLong pending = new AtomicLong(0);
    private final AtomicLong oldestAgeSeconds = new AtomicLong(0);

    public RatingEventPublicationMetrics(JdbcTemplate jdbcTemplate, MeterRegistry registry) {
        this.jdbcTemplate = jdbcTemplate;
        registry.gauge("rating.event.publication.pending", pending);
        registry.gauge("rating.event.publication.oldest.age.seconds", oldestAgeSeconds);
    }

    @Scheduled(fixedRateString = "${record.rating.metrics.refresh-ms:15000}")
    public void refresh() {
        try {
            jdbcTemplate.query(BACKLOG_SQL, rs -> {
                pending.set(rs.getLong("pending"));
                oldestAgeSeconds.set(rs.getLong("oldest_age_seconds"));
            }, RatingPopulationChangedEvent.class.getName(), RatingScoreChangedEvent.class.getName());
        } catch (RuntimeException e) {
            // 메트릭 갱신 실패가 서비스에 영향 주지 않게 흡수한다. 다음 주기에 다시 시도한다.
            log.warn("[rating-metrics] event_publication backlog refresh failed", e);
        }
    }
}
