package com.limbing.limbing.rank.internal.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * [INTERNAL] 랭크 성취 평가 전용 풀 (RANK-008).
 *
 * <p>스레드를 1 개로 둔다. 평가 트랜잭션은 스냅샷·스코프 잠금을 기다리는 동안 커넥션을 쥐므로(Hikari 풀 10),
 * 평가가 커넥션을 동시에 여럿 잡아 요청 처리를 굶기지 않게 한다. 레이팅 재계산 풀과 나눈 이유도 같다 —
 * 평가가 밀려도 레이팅 반영은 밀리지 않는다.
 */
@Configuration
public class RankAchievementAsyncConfig {

    public static final String RANK_ACHIEVEMENT_EXECUTOR = "rankAchievementExecutor";

    @Bean(RANK_ACHIEVEMENT_EXECUTOR)
    public Executor rankAchievementExecutor(RankAchievementProperties properties, MeterRegistry registry) {
        Counter rejected = Counter.builder("rank.achievement.rejected")
                .description("랭크 성취 평가 executor 가 큐 포화로 거부(유실)한 태스크 수")
                .register(registry);

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(properties.executorQueueCapacity());
        executor.setThreadNamePrefix("rank-achievement-");
        executor.setRejectedExecutionHandler((r, exec) -> {
            rejected.increment();
            // AbortPolicy 의미(거부 시 예외)를 유지한다 — 세그먼트 경로는 예외가 publication 을 미완료로 남겨 재발행
            // 대상이 된다. publication 이 없는 레이팅 평가 경로는 발행자가 이 예외를 흡수하고 평가를 버린다.
            new ThreadPoolExecutor.AbortPolicy().rejectedExecution(r, exec);
        });
        executor.initialize();

        Gauge.builder("rank.achievement.executor.queue.size", executor,
                        e -> e.getThreadPoolExecutor().getQueue().size())
                .description("랭크 성취 평가 executor 대기열 길이")
                .register(registry);
        return executor;
    }
}
