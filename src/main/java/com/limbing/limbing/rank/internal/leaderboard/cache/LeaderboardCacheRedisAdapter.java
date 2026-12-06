package com.limbing.limbing.rank.internal.leaderboard.cache;

import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardCachePort;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * [INTERNAL] 리더보드 첫 페이지 Redis 캐시 (RANK-003 ⑧).
 *
 * <p>[무효화] 레이팅 저장값이 바뀔 때 지우지 않고 TTL 만료로 갈음한다. 레이팅은 기록 변경 이벤트와 일 1회 배치로
 * 사용자마다 흩어져 바뀌는데, 그때마다 전역 첫 페이지를 지우면 캐시가 거의 늘 비어 있다. 공유 순위판이라 수 분의
 * 지연은 허용 범위이며 그 상한이 {@link #TTL} 이다({@code RankCacheAdapter} 와 같은 값).
 */
@Slf4j
@Component
class LeaderboardCacheRedisAdapter implements LeaderboardCachePort {

    static final Duration TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    LeaderboardCacheRedisAdapter(StringRedisTemplate redisTemplate,
            @Qualifier("redisObjectMapper") ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 캐시는 성능 최적화이지 정합성 요소가 아니다. Redis 장애로 리더보드가 500 이 되지 않도록 읽기·쓰기 실패를
     * 모두 삼킨다. 역직렬화 실패도 미스로 친다 — 포맷이 바뀐 옛 payload 때문에 응답이 죽으면 안 된다.
     */
    @Override
    public <T> T getOrLoad(String key, Class<T> type, Supplier<T> loader) {
        T cached = read(key, type);
        if (cached != null) {
            return cached;
        }
        T loaded = loader.get();
        write(key, loaded);
        return loaded;
    }

    private <T> T read(String key, Class<T> type) {
        try {
            String cached = redisTemplate.opsForValue().get(key);
            return cached == null ? null : objectMapper.readValue(cached, type);
        } catch (RuntimeException exception) {
            log.warn("[LEADERBOARD-CACHE] read failed, recomputing: key={}", key, exception);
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
            log.warn("[LEADERBOARD-CACHE] write failed, response unaffected: key={}", key, exception);
        }
    }
}
