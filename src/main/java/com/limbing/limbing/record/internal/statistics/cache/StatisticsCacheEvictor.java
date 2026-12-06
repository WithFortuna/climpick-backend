package com.limbing.limbing.record.internal.statistics.cache;

import java.util.Collection;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 통계 모집단을 바꾼 쓰기 작업이 호출하는 무효화 훅.
 *
 * <p>[커밋 후에 버리는 이유] 커밋 전에 버전을 올리면, 커밋되기 전에 들어온 조회가 아직 옛 데이터를
 * 읽어 <em>새</em> 버전 키에 캐싱해 버린다. 그러면 무효화를 하고도 낡은 값이 payload TTL 만큼 남는다.
 * 커밋 직후에 올리면 그 사이의 조회는 옛 버전 키를 쓰므로 캐시가 커밋 전 상태와 일관된다.
 *
 * <p>커밋과 INCR 사이에 프로세스가 죽으면 무효화가 유실되지만, 그 창을 닫으려면 Redis 를 트랜잭션에
 * 끌어들여야 해서 닫지 않는다. payload TTL(1시간)이 그 창의 상한이다.
 *
 * <p>동기화 등록은 기존 트랜잭션에 콜백을 다는 것이라 경계를 넓히거나 좁히지 않는다
 * ({@code RecordConfirmService} 의 afterCommit 트리거와 같은 방식).
 */
@Component
@RequiredArgsConstructor
public class StatisticsCacheEvictor {

    private final StatisticsCacheAdapter statisticsCacheAdapter;

    public void evict(Long userId) {
        evictAll(Set.of(userId));
    }

    /** 철거 전파처럼 한 번에 여러 사용자의 통계가 틀어지는 경우. */
    public void evictAll(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return;
        }
        Set<Long> targets = Set.copyOf(userIds);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            bump(targets);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                bump(targets);
            }
        });
    }

    private void bump(Set<Long> userIds) {
        userIds.forEach(statisticsCacheAdapter::bumpVersion);
    }
}
