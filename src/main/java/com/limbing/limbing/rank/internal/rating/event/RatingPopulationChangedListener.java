package com.limbing.limbing.rank.internal.rating.event;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.rank.internal.config.RatingAsyncConfig;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshMode;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshService;
import com.limbing.limbing.record.RatingPopulationChangedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 모집단이 바뀐 사용자의 레이팅을 다시 계산한다 (USER-003 ⑱ⓐ).
 *
 * <p>커밋 이후(AFTER_COMMIT)에 별도 스레드에서 돈다 — 6 개월 창 스캔은 기록 등록 응답에 필요한
 * 일이 아니다. 그 대가로 레이팅은 최종적 일관성을 가진다(완등 직후 프로필을 열면 아직 옛 값일 수 있다).
 *
 * <p>트랜잭션은 반영 단계({@code RatingApplier})가 {@code REQUIRES_NEW} 로 연다 — Spring 6.1+ 는
 * {@code @TransactionalEventListener} 와 {@code REQUIRED} 조합을 기동 시점에 거부한다.
 *
 * <p>비동기라 실패해도 호출자에게 전파되지 않는다. Modulith {@code event_publication} 에 미완료로
 * 남고, 남는 어긋남은 stale 갱신 배치가 흡수한다.
 *
 * <p>사용자 행동(기록 등록·수정·삭제)이 낸 이벤트라 반영되면 랭크 성취를 평가해 알린다(RANK-008, NOTIFY).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RatingPopulationChangedListener {

    private final RatingRefreshService ratingRefreshService;

    @Async(RatingAsyncConfig.RATING_EXECUTOR)
    @TransactionalEventListener
    public void handle(RatingPopulationChangedEvent event) {
        try {
            ratingRefreshService.refresh(event.userId(), RatingRefreshMode.NOTIFY);
        } catch (RuntimeException e) {
            // 비동기라 호출자에게 전파되지 않는다. 조용히 사라지지 않도록 남긴다.
            log.error("[user-rating] failed to recalculate: userId={}", event.userId(), e);
            throw e;
        }
    }
}
