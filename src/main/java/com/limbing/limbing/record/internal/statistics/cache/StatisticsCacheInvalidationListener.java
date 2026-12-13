package com.limbing.limbing.record.internal.statistics.cache;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.record.internal.config.StatisticsCacheAsyncConfig;
import com.limbing.limbing.record.internal.statistics.StatisticsChangedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 통계가 바뀐 사용자의 캐시 버전을 올린다.
 *
 * <p>[커밋 후에 버리는 이유] 커밋 전에 버전을 올리면, 커밋되기 전에 들어온 조회가 아직 옛 데이터를
 * 읽어 <em>새</em> 버전 키에 캐싱해 버린다. 그러면 무효화를 하고도 낡은 값이 payload TTL 만큼 남는다.
 * 커밋 뒤에 올리면 새 버전을 읽은 조회는 반드시 커밋된 데이터를 본다.
 *
 * <p>[별도 스레드인 이유] 커밋 스레드에서 Redis 를 부르면 커넥션 반납 전이라, Redis 순단 시 쓰기 트랜잭션마다
 * 커넥션을 타임아웃만큼 더 쥐어 풀이 마른다.
 *
 * <p>[실패를 다시 던지는 이유] 실패한 publication 은 Modulith {@code event_publication} 에 미완료로 남고
 * {@code EventPublicationResubmitScheduler} 가 다시 태운다. 커밋 직후 프로세스가 죽거나 Redis 가 순단돼도
 * 무효화가 유실되지 않고 재발행 주기 안에 따라잡는다. 버전을 한 번 더 올리는 것은 캐시 미스일 뿐이라 재발행에 안전하다.
 *
 * <p>{@code fallbackExecution}: 트랜잭션 없이 발행돼도 버리지 않고 곧바로 처리한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class StatisticsCacheInvalidationListener {

    private final StatisticsCacheAdapter statisticsCacheAdapter;

    @Async(StatisticsCacheAsyncConfig.STATISTICS_CACHE_EXECUTOR)
    @TransactionalEventListener(fallbackExecution = true)
    public void handle(StatisticsChangedEvent event) {
        try {
            statisticsCacheAdapter.bumpVersion(event.userId());
        } catch (RuntimeException exception) {
            // 낡은 통계가 재발행 전까지 보일 수 있다. 조용히 삼키면 payload TTL 까지 틀린 값이 남는다.
            log.error("[STATISTICS-CACHE] invalidation failed, will be resubmitted: userId={}", event.userId(),
                    exception);
            throw exception;
        }
    }
}
