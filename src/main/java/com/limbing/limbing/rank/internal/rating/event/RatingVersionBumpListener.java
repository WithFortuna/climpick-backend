package com.limbing.limbing.rank.internal.rating.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.rating.service.RatingVersionService;
import com.limbing.limbing.record.RatingPopulationChangedEvent;
import com.limbing.limbing.record.RatingScoreChangedEvent;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 레이팅 모집단·표본 점수를 바꾼 쓰기 트랜잭션 안에서 {@code rating_version} 을 올린다.
 *
 * <p>[동기·같은 트랜잭션] {@code @TransactionalEventListener} 가 아니라 순수 {@code @EventListener} 다.
 * version 증가가 기록 저장과 같은 트랜잭션이어야 롤백 시 함께 되돌아가고, 커밋 순간 그 이전에 시작한
 * 재계산이 전부 무효가 된다. 여기서 던진 예외는 발행자에게 그대로 전파돼 쓰기 트랜잭션을 되돌린다.
 *
 * <p>record 가 rank 를 모르는 방향(rank → record)을 지키려고 동기 호출 대신 이벤트로 받는다.
 * 재계산은 같은 이벤트를 커밋 후 비동기로 받는 {@code RatingPopulationChangedListener}·
 * {@code RatingScoreChangedListener} 가 한다.
 */
@Component
@RequiredArgsConstructor
class RatingVersionBumpListener {

    private final RatingVersionService ratingVersionService;

    @EventListener
    public void onPopulationChanged(RatingPopulationChangedEvent event) {
        ratingVersionService.bump(event.userId());
    }

    @EventListener
    public void onScoreChanged(RatingScoreChangedEvent event) {
        ratingVersionService.bump(event.userId());
    }
}
