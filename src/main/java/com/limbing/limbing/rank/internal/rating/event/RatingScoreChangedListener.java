package com.limbing.limbing.rank.internal.rating.event;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.rank.internal.config.RatingAsyncConfig;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshMode;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshService;
import com.limbing.limbing.record.RatingScoreChangedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 표본 점수가 바뀐 사용자의 레이팅을 다시 계산한다. version 증가는
 * {@link RatingVersionBumpListener} 가 발행 트랜잭션 안에서 끝냈으므로 여기는 refresh 만 한다.
 *
 * <p>AFTER_COMMIT·비동기·{@code REQUIRES_NEW}·실패 흡수(stale 배치)의 구조와 이유는
 * {@link RatingPopulationChangedListener} 와 같다.
 *
 * <p>이 이벤트는 관리자 작업(체계 정정·맵핑 변경)만 낸다. 관리자 출처 재계산은 알리지 않고 랭크 성취 스냅샷만
 * 맞춘다(RANK-008, SILENT).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RatingScoreChangedListener {

    private final RatingRefreshService ratingRefreshService;

    @Async(RatingAsyncConfig.RATING_EXECUTOR)
    @TransactionalEventListener
    public void handle(RatingScoreChangedEvent event) {
        try {
            ratingRefreshService.refresh(event.userId(), RatingRefreshMode.SILENT);
        } catch (RuntimeException e) {
            // 비동기라 호출자에게 전파되지 않는다. 조용히 사라지지 않도록 남긴다.
            log.error("[user-rating] failed to recalculate: userId={}", event.userId(), e);
            throw e;
        }
    }
}
