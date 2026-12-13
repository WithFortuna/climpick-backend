package com.limbing.limbing.record.internal.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 통계 캐시 무효화 전용 풀.
 *
 * <p>Redis INCR 한 번이라 가볍다. 다른 풀과 나누는 이유는 Redis 장애로 이 작업이 타임아웃까지 붙잡혀도
 * 알림·레이팅 같은 다른 비동기 작업이 밀리지 않게 하기 위해서다.
 *
 * <p>큐가 차면 버린다. 예외로 거절하면 커밋을 마친 호출자 쪽으로 오류가 새고, 호출자 스레드에서 실행하면
 * 커밋 스레드가 Redis 를 기다리게 돼 이 풀을 둔 의미가 없다. 버린 작업의 publication 은 미완료로 남아
 * 재발행 스케줄러가 다시 태운다.
 *
 * <p>{@code @EnableAsync} 를 여기에도 둔다. 다른 모듈 설정에 기대면 그 설정이 빠질 때 이 리스너가 조용히 동기로 돈다.
 */
@Slf4j
@Configuration
@EnableAsync
public class StatisticsCacheAsyncConfig {

    public static final String STATISTICS_CACHE_EXECUTOR = "statisticsCacheInvalidationExecutor";

    @Bean(STATISTICS_CACHE_EXECUTOR)
    public Executor statisticsCacheInvalidationExecutor(MeterRegistry registry) {
        Counter rejected = Counter.builder("statistics.cache.invalidation.rejected")
                .description("통계 캐시 무효화 executor 가 큐 포화로 버린 태스크 수 (publication 재발행으로 복구)")
                .register(registry);

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("statistics-cache-");
        executor.setRejectedExecutionHandler((task, pool) -> {
            rejected.increment();
            log.warn("[STATISTICS-CACHE] invalidation queue full, dropped (publication will be resubmitted)");
        });
        executor.initialize();
        return executor;
    }
}
