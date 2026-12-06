package com.limbing.limbing.record.internal.event.rating;

import java.util.Collection;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.RatingScoreChangedEvent;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 레이팅 표본 점수를 바꾼 쓰기 작업(난이도 축 정정)이 호출하는 훅.
 *
 * <p>호출자 트랜잭션 안에서 불러야 하는 이유, 정렬이 필수인 이유는 모두
 * {@link RatingPopulationChangedPublisher} 와 같다 — 이벤트 타입만 다르다.
 */
@Component
@RequiredArgsConstructor
public class RatingScoreChangedPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public void publish(Long userId) {
        eventPublisher.publishEvent(new RatingScoreChangedEvent(userId));
    }

    public void publishAll(Collection<Long> userIds) {
        List<Long> ordered = userIds.stream().distinct().sorted().toList();
        ordered.forEach(this::publish);
    }
}
