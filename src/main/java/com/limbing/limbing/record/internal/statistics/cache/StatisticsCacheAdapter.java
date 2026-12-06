package com.limbing.limbing.record.internal.statistics.cache;

import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * [INTERNAL] 통계 응답 Redis 캐시.
 *
 * <p>[키 설계] {@code stats:{userId}:v{version}:{tab}[:{variant}]} — 사용자별 버전을 키에 섞는다.
 * 무효화는 그 사용자의 버전을 INCR 하는 것으로 끝나고 옛 키는 TTL 로 알아서 사라진다.
 * 이렇게 한 이유는 무효화 대상을 호출부가 특정할 수 없기 때문이다 — 기록 수정으로 {@code climb_date} 가
 * 바뀌면 두 달의 캐시가 함께 틀어지는데 어느 두 달인지 호출부가 알기 어렵고, lifetime·missions·
 * completion-trend 는 애초에 월 축이 없다. 대안인 {@code stats:{userId}:*} 패턴 삭제는 SCAN 이라 비싸고
 * {@code allEntries} 비우기는 남의 캐시까지 날린다.
 *
 * <p>[Spring Cache 를 쓰지 않은 이유] 이 프로젝트는 Jackson 3({@code tools.jackson})를 쓰는데
 * {@code RedisCacheManager} 의 기본 직렬화는 Jackson 2 계열이라, 붙이려면 convention §4 이 지정한
 * {@code redisObjectMapper} 를 우회하거나 별도 serializer 어댑터를 만들어야 한다. 또 버전 키는
 * 키를 만들기 전에 Redis 를 한 번 읽어야 해서 {@code @Cacheable} 의 SpEL 과 잘 맞지 않는다.
 * 기존 {@code GymCacheAdapter} 와 같은 수동 방식이 새로 드는 코드가 더 적다.
 */
@Slf4j
@Component
public class StatisticsCacheAdapter {

    private static final String KEY_PREFIX = "stats:";
    private static final String VERSION_PREFIX = "stats:ver:";
    private static final long INITIAL_VERSION = 0L;

    /**
     * 세부규칙 ⑦ 은 24시간이라 적었지만 1시간으로 줄였다. 되돌리지 마라 — 명세의 24시간은 성능 상한이지
     * 정합성 요구가 아니고, 이 값이 곧 <b>낡은 통계가 나갈 수 있는 최대 시간</b>이기 때문이다.
     *
     * <p>Redis 가 재시작이 아니라 <b>순단</b>될 때 그렇게 된다. 그 사이 커밋된 쓰기의 INCR 이 실패해
     * 버전이 뒤처지는데, payload 는 TTL 이 남아 살아남는다. 복구되면 그 낡은 payload 가 히트한다.
     * 재시작이면 payload 도 함께 날아가 안전하지만 순단은 아니다.
     */
    static final Duration TTL = Duration.ofHours(1);

    /**
     * 버전 키는 payload 보다 반드시 오래 살아야 한다. 먼저 사라지면 버전이 0 으로 되돌아가면서
     * 아직 TTL 이 남은 옛 payload 가 되살아나 무효화가 없던 일이 된다.
     * payload 를 1시간으로 줄이면서 두 값의 격차가 더 벌어져 이 조건은 그대로 안전하다.
     */
    private static final Duration VERSION_TTL = Duration.ofDays(30);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    StatisticsCacheAdapter(StringRedisTemplate redisTemplate,
            @Qualifier("redisObjectMapper") ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 캐시는 성능 최적화이지 정합성 요소가 아니다. 통계는 캐시 없이도 완전히 동작하는 순수 조회라
     * Redis 장애로 화면 5개가 통째로 500 이 되지 않도록 읽기·쓰기 실패를 모두 삼킨다.
     */
    public <T> T getOrLoad(Long userId, StatisticsCacheTab tab, String variant, Class<T> type, Supplier<T> loader) {
        String key;
        try {
            key = key(userId, tab, variant);
        } catch (RuntimeException exception) {
            // 버전을 모르면 캐시를 아예 건너뛴다. 0 으로 가정하면 무효화 전 payload 를 되살릴 수 있다.
            log.warn("[STATISTICS-CACHE] version read failed, bypassing cache: userId={}, tab={}", userId, tab,
                    exception);
            return loader.get();
        }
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
            log.warn("[STATISTICS-CACHE] read failed, recomputing: key={}", key, exception);
            return null;
        }
    }

    private void write(String key, Object value) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), TTL);
        } catch (RuntimeException exception) {
            log.warn("[STATISTICS-CACHE] write failed, response unaffected: key={}", key, exception);
        }
    }

    /**
     * 무효화. 옛 버전의 키들은 지우지 않고 TTL 로 만료시킨다 — 지우려면 결국 SCAN 이 필요하다.
     *
     * <p>읽기·쓰기 실패와 달리 여기는 ERROR 다. 조용히 삼키면 낡은 통계가 payload TTL 만큼
     * 그대로 남아 사용자에게 <b>틀린 값</b>이 보인다 — 나머지 둘은 최악이 재계산일 뿐이다.
     */
    public void bumpVersion(Long userId) {
        String versionKey = VERSION_PREFIX + userId;
        try {
            redisTemplate.opsForValue().increment(versionKey);
            redisTemplate.expire(versionKey, VERSION_TTL);
        } catch (RuntimeException exception) {
            log.error("[STATISTICS-CACHE] invalidation failed, stale statistics may persist up to TTL: userId={}",
                    userId, exception);
        }
    }

    String key(Long userId, StatisticsCacheTab tab, String variant) {
        StringBuilder key = new StringBuilder(KEY_PREFIX)
                .append(userId)
                .append(":v").append(version(userId))
                .append(':').append(tab.segment());
        if (variant != null) {
            key.append(':').append(variant);
        }
        return key.toString();
    }

    private long version(Long userId) {
        String version = redisTemplate.opsForValue().get(VERSION_PREFIX + userId);
        return version == null ? INITIAL_VERSION : Long.parseLong(version);
    }
}
