package com.limbing.limbing.rank.internal.achievement.monitoring;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshMode;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 랭크 성취 평가의 처리 밀림·유실·결과를 감시하는 메트릭 (RANK-008).
 *
 * <p>성취 평가 리스너는 FQN 이 {@code ...rank.internal.achievement.event.*} 라 {@code LISTENER_ID} 로 골라낸다 —
 * 입력 이벤트 중 {@code RecordPublishedEvent} 는 record 소유라 {@code EVENT_TYPE} 으로는 레이팅 이벤트와 섞인다.
 * 스크래이프마다 DB 를 때리지 않도록 {@code @Scheduled} 로 주기 갱신하고 게이지는 값만 읽는다.
 *
 * <p>{@code rank.achievement.applied{mode}} 와 {@code rank.achievement.evaluation} 건수를 대조하면 반영 커밋과
 * 평가 이벤트 발행 사이에서 잃은 평가를 셀 수 있다.
 */
@Slf4j
@Component
public class RankAchievementMetrics {

    private static final String ACHIEVEMENT_LISTENER_LIKE = "%.rank.internal.achievement.%";

    private static final String BACKLOG_SQL = """
            SELECT COUNT(*) AS pending,
                   COALESCE(TIMESTAMPDIFF(SECOND, MIN(PUBLICATION_DATE), NOW(6)), 0) AS oldest_age_seconds
            FROM EVENT_PUBLICATION
            WHERE COMPLETION_DATE IS NULL
              AND LISTENER_ID LIKE ?
            """;

    private final JdbcTemplate jdbcTemplate;
    private final MeterRegistry registry;
    private final AtomicLong pending = new AtomicLong(0);
    private final AtomicLong oldestAgeSeconds = new AtomicLong(0);
    private final Counter silentFailed;
    private final Map<EvaluationPath, Timer> evaluations = new EnumMap<>(EvaluationPath.class);
    /** 태그 값은 직렬화 {@code kind} 이름과 같게 둔다 — 알림 유형·로그와 같은 이름으로 대조하기 위해서다. */
    private final Map<Class<?>, String> kindNames = Arrays.stream(
                    RankAchievement.class.getAnnotation(JsonSubTypes.class).value())
            .collect(Collectors.toUnmodifiableMap(JsonSubTypes.Type::value, JsonSubTypes.Type::name));

    public RankAchievementMetrics(JdbcTemplate jdbcTemplate, MeterRegistry registry) {
        this.jdbcTemplate = jdbcTemplate;
        this.registry = registry;
        registry.gauge("rank.achievement.event.publication.pending", pending);
        registry.gauge("rank.achievement.event.publication.oldest.age.seconds", oldestAgeSeconds);
        this.silentFailed = Counter.builder("rank.achievement.silent.failed")
                .description("알리지 않는 성취 스냅샷 덮어쓰기 실패 수. 다음 알리는 평가가 교정한다")
                .register(registry);
        for (EvaluationPath path : EvaluationPath.values()) {
            evaluations.put(path, Timer.builder("rank.achievement.evaluation")
                    .description("랭크 성취 평가·스냅샷 덮어쓰기 소요 시간(경로별)")
                    .tag("path", path.name())
                    .register(registry));
        }
        // 한 번도 반영되지 않은 mode·유형도 0 으로 보여야 증가율 경보가 첫 건부터 동작한다.
        for (RatingRefreshMode mode : RatingRefreshMode.values()) {
            appliedCounter(mode);
        }
        kindNames.values().forEach(this::unlockedCounter);
    }

    public void recordApplied(RatingRefreshMode mode) {
        appliedCounter(mode).increment();
    }

    public void recordSilentFailure() {
        silentFailed.increment();
    }

    public void recordUnlocked(List<RankAchievement> achievements) {
        achievements.forEach(achievement -> unlockedCounter(kindNames.get(achievement.getClass())).increment());
    }

    public Timer evaluationTimer(EvaluationPath path) {
        return evaluations.get(path);
    }

    @Scheduled(fixedRateString = "${limbing.rank.achievement.metrics.refresh-ms:15000}")
    public void refresh() {
        try {
            jdbcTemplate.query(BACKLOG_SQL, rs -> {
                pending.set(rs.getLong("pending"));
                oldestAgeSeconds.set(rs.getLong("oldest_age_seconds"));
            }, ACHIEVEMENT_LISTENER_LIKE);
        } catch (RuntimeException e) {
            // 메트릭 갱신 실패가 서비스에 영향 주지 않게 흡수한다. 다음 주기에 다시 시도한다.
            log.warn("[rank-achievement-metrics] event_publication backlog refresh failed", e);
        }
    }

    /**
     * 평가 소요를 경로별로 나눈다. {@code RATING_NOTIFY} 건수를 {@code rank.achievement.applied{mode=NOTIFY}} 와
     * 대조해야 반영 커밋과 평가 이벤트 발행 사이에서 잃은 평가가 드러난다 — 덮어쓰기·세그먼트 평가가 섞이면 등식이 깨진다.
     */
    public enum EvaluationPath {
        RATING_NOTIFY,
        RATING_SILENT,
        SEGMENT
    }

    private Counter appliedCounter(RatingRefreshMode mode) {
        return Counter.builder("rank.achievement.applied")
                .description("레이팅 재계산이 반영된 건수(mode 별)")
                .tag("mode", mode.name())
                .register(registry);
    }

    private Counter unlockedCounter(String type) {
        return Counter.builder("rank.achievement.unlocked")
                .description("새로 달성해 알림 대상이 된 랭크 성취 수(유형별)")
                .tag("type", type)
                .register(registry);
    }
}
