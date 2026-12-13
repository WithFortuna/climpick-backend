package com.limbing.limbing.record.internal.statistics;

import java.util.Collection;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 통계 모집단을 바꾼 쓰기 작업이 호출하는 훅.
 *
 * <p>호출자는 "통계가 바뀌었다"는 사실만 알린다. 캐시를 어떻게 버릴지는 리스너가 정하고, 커밋 뒤 별도 스레드에서
 * 처리하므로 쓰기 트랜잭션은 Redis 지연·장애와 무관하게 커넥션을 반납한다.
 *
 * <p>호출자 트랜잭션 안에서 부른다. 롤백되면 이벤트도 함께 사라져 바뀌지 않은 통계를 무효화하지 않는다.
 */
@Component
@RequiredArgsConstructor
public class StatisticsChangedPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public void publish(Long userId) {
        eventPublisher.publishEvent(new StatisticsChangedEvent(userId));
    }

    /** 철거 전파처럼 한 트랜잭션이 여러 사용자의 통계를 틀어지게 하는 경우. */
    public void publishAll(Collection<Long> userIds) {
        userIds.stream().distinct().forEach(this::publish);
    }
}
