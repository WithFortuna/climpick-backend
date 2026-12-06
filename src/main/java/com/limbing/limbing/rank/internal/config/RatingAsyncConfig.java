package com.limbing.limbing.rank.internal.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * [INTERNAL] 레이팅 재계산 전용 풀.
 *
 * <p>재계산은 6 개월 창 스캔 + gym API 배치 조회라 카운트 증감보다 훨씬 무겁다. 카운트 풀을 함께
 * 쓰면 재계산이 큐를 채워 팔로워 수 반영이 밀린다.
 *
 * <p>스레드가 여럿이라 같은 사용자의 재계산이 겹칠 수 있고, 그래서 느린 계산이 나중에 도착해
 * 최신 값을 덮어쓰는 일이 생긴다. 이는 {@code rank_user_ratings.rating_version} 비교로 막는다.
 * 풀을 1 로 줄이면 가드 없이 풀리지만 서로 다른 사용자의 재계산까지 한 줄로 묶여 처리량을 잃는다.
 */
@Configuration
public class RatingAsyncConfig {

    public static final String RATING_EXECUTOR = "ratingRecalculationExecutor";
    public static final String RATING_FULL_RECALCULATION_EXECUTOR = "ratingFullRecalculationExecutor";

    @Bean(RATING_EXECUTOR)
    public Executor ratingRecalculationExecutor(MeterRegistry registry) {
        // rejected task를 세는 카운터를 붙여 rating_recalc_rejected_total 로 노출한다.
        Counter rejected = Counter.builder("rating.recalc.rejected")
                .description("레이팅 재계산 executor 가 큐 포화로 거부(유실)한 태스크 수")
                .register(registry);

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("rating-recalc-");
        executor.setRejectedExecutionHandler((r, exec) -> {
            rejected.increment();
            // 기존 AbortPolicy 의미(거부 시 예외)를 그대로 유지한다 — 세는 것만 추가한다.
            new ThreadPoolExecutor.AbortPolicy().rejectedExecution(r, exec);
        });
        executor.initialize();
        return executor;
    }

    /**
     * 관리자 전체 재계산 전용. 요청 스레드에서 돌리면 사용자 수만큼 응답이 늦어지고, 이벤트용 풀을 쓰면 그동안
     * 기록 저장이 띄운 재계산이 밀린다. 한 번에 하나만 돌면 되므로 스레드 1 개에 대기열 없이 둔다 — 실행 중에 온
     * 요청은 거부되어 409 로 돌아간다. 다른 인스턴스가 락을 쥐고 있으면 ShedLock 이 조용히 건너뛴다.
     */
    @Bean(RATING_FULL_RECALCULATION_EXECUTOR)
    public Executor ratingFullRecalculationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(0);
        executor.setThreadNamePrefix("rating-full-recalc-");
        executor.initialize();
        return executor;
    }
}
