package com.limbing.limbing.rank.internal.achievement.event;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] {@link RatingAppliedEvent} 발행 전용 빈.
 *
 * <p>레이팅 재계산({@code RatingRefreshService.refresh})에는 트랜잭션이 없다. 트랜잭션 없이 발행하면
 * {@code @TransactionalEventListener} 가 이벤트를 조용히 버리고 publication 도 남지 않으므로, 발행만 하는 짧은
 * 독립 트랜잭션을 연다. 같은 빈 안의 자기 호출은 프록시를 거치지 않아 빈을 나눴다. 레이팅 반영 트랜잭션에 쓰기를
 * 더하지 않으려고 반영과 합치지 않는다.
 */
@Component
@RequiredArgsConstructor
public class RatingAppliedEventPublisher {

    private final ApplicationEventPublisher eventPublisher;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void publish(Long userId) {
        eventPublisher.publishEvent(new RatingAppliedEvent(userId));
    }
}
