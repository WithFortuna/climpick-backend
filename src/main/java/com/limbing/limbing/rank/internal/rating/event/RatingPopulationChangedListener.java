package com.limbing.limbing.rank.internal.rating.event;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.rank.internal.achievement.event.RatingAppliedEvent;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.AppliedMode;
import com.limbing.limbing.rank.internal.config.RatingAsyncConfig;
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
 * <p>사용자 행동(기록 등록·수정·삭제)이 낸 이벤트라 반영되면 랭크 성취 평가 이벤트를 낸다(RANK-008, NOTIFY).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RatingPopulationChangedListener {

    private final RatingRefreshService ratingRefreshService;
    private final ApplicationEventPublisher eventPublisher;
    private final RankAchievementMetrics rankAchievementMetrics;

    @Async(RatingAsyncConfig.RATING_EXECUTOR)
    @TransactionalEventListener
    public void handle(RatingPopulationChangedEvent event) {
        boolean applied;
        try {
            applied = ratingRefreshService.refresh(event.userId());
        } catch (RuntimeException e) {
            // 비동기라 호출자에게 전파되지 않는다. 조용히 사라지지 않도록 남긴다.
            log.error("[user-rating] failed to recalculate: userId={}", event.userId(), e);
            throw e;
        }
        if (applied) {
            rankAchievementMetrics.recordApplied(AppliedMode.NOTIFY);
            publishAchievementEvaluation(event.userId());
        }
    }

    /**
     * 성취 평가는 best-effort 라 발행 실패가 레이팅 재계산 실패로 번지지 않게 흡수한다. 레이팅은 이미 반영됐다 —
     * 다시 던지면 publication 이 재발행돼 재계산만 헛돈다. 평가 풀이 가득 차 거부되는 경우가 여기로 온다(거부 수는
     * 풀이 {@code rank.achievement.rejected} 로 센다). 놓친 평가는 다음 평가가 같은 전이를 보고 늦게라도 알린다.
     */
    private void publishAchievementEvaluation(Long userId) {
        try {
            eventPublisher.publishEvent(new RatingAppliedEvent(userId));
        } catch (RuntimeException e) {
            log.warn("[rank-achievement] rating achievement evaluation dropped: userId={}", userId, e);
        }
    }
}
