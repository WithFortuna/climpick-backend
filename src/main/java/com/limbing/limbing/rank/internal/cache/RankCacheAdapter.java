package com.limbing.limbing.rank.internal.cache;

import java.time.Duration;
import java.util.StringJoiner;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * [INTERNAL] 랭크 보드 응답 Redis 캐시 (10.1 ⑨).
 *
 * <p>[키 설계] {@code rank:{board}:{params...}} — 보드 순위는 보는 사람과 무관하므로 같은 파라미터면 같은 키다.
 * 보는 사람마다 다른 값(내 행, 차단 마스킹)은 캐시한 모집단 위에서 호출부가 입힌다.
 *
 * <p>[무효화] 명시적 무효화 없이 TTL 만료로 갈음한다. 톺아보기·세그먼트 보드는 필터 조합이 많아 기록 하나가
 * 바뀔 때 어느 키가 틀어지는지 특정하기 어렵고, 패턴 삭제는 SCAN 이라 비싸다. 공유 순위판이라 수 분의 지연은
 * 허용 범위이며, 그 상한이 {@link #TTL} 이다.
 *
 * <p>[Spring Cache 를 쓰지 않은 이유] {@code StatisticsCacheAdapter} 와 같다 — convention §4 의
 * {@code redisObjectMapper}(Jackson 3)로 직렬화해야 한다.
 */
@Slf4j
@Component
public class RankCacheAdapter {

    private static final String KEY_PREFIX = "rank:";
    private static final String NULL_SEGMENT = "-";

    static final Duration TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    RankCacheAdapter(StringRedisTemplate redisTemplate,
            @Qualifier("redisObjectMapper") ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * {@code rank:{board}:{p1}:{p2}...}. null 파라미터는 {@code -} 로 적어 자리를 지킨다 — 빼면
     * {@code (null, A)} 와 {@code (A, null)} 이 같은 키가 된다.
     */
    public static String key(String board, Object... params) {
        StringJoiner key = new StringJoiner(":", KEY_PREFIX, "");
        key.add(board);
        for (Object param : params) {
            key.add(param == null ? NULL_SEGMENT : param.toString());
        }
        return key.toString();
    }

    /**
     * 캐시는 성능 최적화이지 정합성 요소가 아니다. 보드는 캐시 없이도 완전히 동작하는 순수 조회라
     * Redis 장애로 화면이 500 이 되지 않도록 읽기·쓰기 실패를 모두 삼킨다.
     *
     * @param key {@link #key} 로 만든 키
     */
    public <T> T getOrLoad(String key, Class<T> type, Supplier<T> loader) {
        T cached = read(key, type);
        if (cached != null) {
            return cached;
        }
        T loaded = loader.get();
        write(key, loaded);
        return loaded;
    }

    /** 역직렬화 실패도 캐시 미스로 취급한다 — 포맷이 바뀐 옛 payload 때문에 응답이 죽으면 안 된다. */
    private <T> T read(String key, Class<T> type) {
        try {
            String cached = redisTemplate.opsForValue().get(key);
            return cached == null ? null : objectMapper.readValue(cached, type);
        } catch (RuntimeException exception) {
            log.warn("[RANK-CACHE] read failed, recomputing: key={}", key, exception);
            return null;
        }
    }

    private void write(String key, Object value) {
        if (value == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), TTL);
        } catch (RuntimeException exception) {
            log.warn("[RANK-CACHE] write failed, response unaffected: key={}", key, exception);
        }
    }
}
