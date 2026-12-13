package com.limbing.limbing.record.internal.event.rating;

import java.util.Collection;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.limbing.limbing.record.RatingPopulationChangedEvent;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 레이팅 모집단을 바꾼 쓰기 작업이 호출하는 훅 (USER-003 ⑱ⓐ).
 *
 * <p>호출자 트랜잭션 안에서 불러야 한다. rank 가 이 이벤트를 동기로 받아 같은 트랜잭션에서 version 을
 * 올리므로 롤백 시 함께 되돌아가고, 재계산은 커밋된 뒤에만 돈다.
 *
 * <p>{@code statisticsChangedPublisher.publish()} 옆에 두되 호출 지점이 같지는 않다 — 통계는
 * {@code outdated} 플래그 변경에도 무효화해야 하지만 레이팅 모집단에는 그 조건이 없다.
 *
 * <p>트랜잭션 끝에서 부르는 것이 좋다. version 증가가 {@code rank_user_ratings} 행에 X 락을 걸고
 * 커밋까지 쥐고 있어, 앞쪽에서 부르면 같은 사용자를 노리는 다른 트랜잭션의 대기가 길어진다.
 */
@Component
@RequiredArgsConstructor
public class RatingPopulationChangedPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public void publish(Long userId) {
        eventPublisher.publishEvent(new RatingPopulationChangedEvent(userId));
    }

    /**
     * 홀드 교체 재귀속처럼 한 트랜잭션이 여러 사용자의 기록을 건드리는 경우.
     *
     * <p><b>정렬이 필수다.</b> 한 트랜잭션이 여러 {@code rank_user_ratings} 행에 락을 잡는데 획득 순서가
     * 매번 다르면, 동시에 도는 다른 트랜잭션과 순환 대기가 생겨 데드락이 난다. 행이 아직 없는 사용자는
     * INSERT 가 되는데, 서로 다른 키의 삽입은 insert intention lock 끼리 충돌하지 않아 정렬만으로 충분하다.
     */
    public void publishAll(Collection<Long> userIds) {
        List<Long> ordered = userIds.stream().distinct().sorted().toList();
        ordered.forEach(this::publish);
    }
}
