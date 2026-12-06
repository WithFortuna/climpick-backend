package com.limbing.limbing.support;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 커밋 뒤 비동기로 이어지는 부수 효과를 통합 테스트 teardown 에서 정리한다.
 *
 * <p>기록 공개·레이팅 반영은 랭크 성취 평가 → 알림 생성까지 다른 스레드에서 이어진다. 알림은 {@code users} 를 FK 로
 * 붙잡으므로, 사용자를 지우기 전에 그 연쇄가 끝나길 기다렸다가 알림을 먼저 지워야 한다. 성취 스냅샷·세그먼트 플래그는
 * FK 가 없지만, 고정 사용자 id 를 다시 쓰는 테스트에서 남은 행이 다음 테스트의 전이 판정을 바꾼다. 실험 노출도
 * FK 는 없지만 남겨 두면 같은 발생 키를 다시 쓰는 테스트의 노출이 dedup 에 걸려 기록되지 않는다.
 */
public final class AsyncSideEffectSupport {

    private static final Logger log = LoggerFactory.getLogger(AsyncSideEffectSupport.class);

    public static final Duration DEFAULT_SETTLE_TIMEOUT = Duration.ofSeconds(10);
    private static final long POLL_INTERVAL_MILLIS = 100;

    /**
     * 연쇄의 각 단계는 다음 이벤트를 발행한 뒤에 자기 publication 을 완료하므로, 사용자를 담은 미완료 publication 이 0 이
     * 되면 연쇄가 끝난 것이다. 실패한 publication 은 영영 남을 수 있어 상한이 지나면 로그만 남기고 진행한다.
     *
     * <p>공유 테스트 DB 에는 다른 테스트가 남긴 실패 publication 이 있으므로 전체가 아니라 이 사용자들을 담은 것만 본다.
     */
    private static final String PENDING_OF_USER = """
            SELECT EVENT_TYPE, LISTENER_ID FROM EVENT_PUBLICATION
            WHERE COMPLETION_DATE IS NULL AND SERIALIZED_EVENT REGEXP ?
            """;

    private AsyncSideEffectSupport() {
    }

    /** 사용자들의 비동기 성취 연쇄가 끝나길 기다린 뒤 알림·실험 노출·성취 스냅샷·세그먼트 플래그를 지운다. users 삭제 직전에 부른다. */
    public static void cleanupAchievementSideEffects(JdbcTemplate jdbcTemplate, Collection<Long> userIds) {
        awaitEventPublicationsSettled(jdbcTemplate, userIds, DEFAULT_SETTLE_TIMEOUT);
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM notifications WHERE recipient_user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM experiment_exposures WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM rank_achievement_snapshots WHERE user_id = ?", userId);
            jdbcTemplate.update("""
                    DELETE l FROM rank_segment_scope_locks l
                    JOIN rank_segment_standings s
                      ON s.gym_id = l.gym_id AND s.board = l.board AND s.period_type = l.period_type
                     AND s.period_key = l.period_key AND s.difficulty_key = l.difficulty_key
                    WHERE s.user_id = ?
                    """, userId);
            jdbcTemplate.update("DELETE FROM rank_segment_standings WHERE user_id = ?", userId);
        }
    }

    public static void awaitEventPublicationsSettled(JdbcTemplate jdbcTemplate, Collection<Long> userIds,
            Duration timeout) {
        if (userIds.isEmpty()) {
            return;
        }
        long deadline = System.nanoTime() + timeout.toNanos();
        List<Map<String, Object>> pending = pendingOf(jdbcTemplate, userIds);
        while (!pending.isEmpty() && System.nanoTime() < deadline) {
            sleepPollInterval();
            pending = pendingOf(jdbcTemplate, userIds);
        }
        if (!pending.isEmpty()) {
            log.warn("[test-teardown] event publications still pending after {}: userIds={}, pending={}",
                    timeout, userIds, pending);
        }
    }

    private static List<Map<String, Object>> pendingOf(JdbcTemplate jdbcTemplate, Collection<Long> userIds) {
        return jdbcTemplate.queryForList(PENDING_OF_USER, userFieldPattern(userIds));
    }

    /** 사용자 id 는 이벤트마다 {@code userId}(레이팅·성취) 또는 {@code ownerId}(기록 공개) 필드에 실린다. */
    private static String userFieldPattern(Collection<Long> userIds) {
        String ids = String.join("|", userIds.stream().map(String::valueOf).toList());
        return "\"(userId|ownerId)\":(" + ids + ")[,}]";
    }

    private static void sleepPollInterval() {
        try {
            Thread.sleep(POLL_INTERVAL_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting for event publications", e);
        }
    }
}
