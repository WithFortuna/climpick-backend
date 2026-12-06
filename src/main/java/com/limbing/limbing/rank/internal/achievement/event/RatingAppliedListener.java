package com.limbing.limbing.rank.internal.achievement.event;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.rank.internal.achievement.service.RatingAchievementEvaluator;
import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 레이팅 반영 뒤 성취를 평가한다 (RANK-008 A·B·D).
 *
 * <p>평가 전용 풀에서 돈다 — 평가는 스냅샷 잠금을 기다리며 커넥션을 쥘 수 있어 레이팅 재계산 풀을 막지 않게 한다.
 * 트랜잭션은 평가기가 연다. 실패는 다시 던져 publication 을 미완료로 남기고, 재발행이 다시 평가한다 — 평가는
 * 스냅샷 차분이라 재실행해도 알림이 두 번 나가지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RatingAppliedListener {

    private final RatingAchievementEvaluator ratingAchievementEvaluator;

    @Async(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    @TransactionalEventListener
    public void handle(RatingAppliedEvent event) {
        try {
            ratingAchievementEvaluator.evaluate(event.userId());
        } catch (RuntimeException e) {
            // 비동기라 호출자에게 전파되지 않는다. 조용히 사라지지 않도록 남긴다.
            log.error("[rank-achievement] rating achievement evaluation failed: userId={}", event.userId(), e);
            throw e;
        }
    }
}
