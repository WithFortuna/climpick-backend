package com.limbing.limbing.rank.internal.achievement.event;

import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.achievement.service.RatingAchievementEvaluator;
import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 레이팅 반영 뒤 성취를 평가한다 (RANK-008 A·B·D). best-effort 다.
 *
 * <p>평가 전용 풀에서 돈다 — 평가는 스냅샷 잠금을 기다리며 커넥션을 쥘 수 있어 레이팅 재계산 풀을 막지 않게 한다.
 * 트랜잭션은 평가기가 연다.
 *
 * <p>publication 을 남기지 않는 평범한 {@code @EventListener} 다. 발행 보장이 필요 없다 — 평가는 스냅샷 차분이라
 * 평가 하나를 잃어도 스냅샷이 그대로 남아, 대개 다음 평가가 같은 전이를 보고 늦게라도 알린다. 그 전에 알리지 않는
 * 동기화(배치·관리자 정정)가 스냅샷을 덮어쓰면 그 알림은 사라지는데, best-effort 라 감수한다. 그래서 실패는 남기기만
 * 하고 다시 던지지 않는다. 다시 던져도 재시도해 줄 주체가 없다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RatingAppliedListener {

    private final RatingAchievementEvaluator ratingAchievementEvaluator;

    @Async(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    @EventListener
    public void handle(RatingAppliedEvent event) {
        try {
            ratingAchievementEvaluator.evaluate(event.userId());
        } catch (RuntimeException e) {
            log.warn("[rank-achievement] rating achievement evaluation failed: userId={}", event.userId(), e);
        }
    }
}
