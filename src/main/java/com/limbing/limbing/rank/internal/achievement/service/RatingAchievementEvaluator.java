package com.limbing.limbing.rank.internal.achievement.service;

import java.time.Instant;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.RankAchievementsUnlockedEvent;
import com.limbing.limbing.rank.TierCelebrationPendingEvent;
import com.limbing.limbing.rank.internal.achievement.domain.AchievementBaseline;
import com.limbing.limbing.rank.internal.achievement.domain.AchievementTransitions;
import com.limbing.limbing.rank.internal.achievement.domain.RatingSnapshotState;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.EvaluationPath;
import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaEntity;
import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaRepository;
import com.limbing.limbing.rank.internal.celebration.service.TierCelebrationReconciler;
import com.limbing.limbing.rank.internal.config.RankAchievementProperties;

import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 사용자 행동으로 레이팅이 반영된 뒤 티어·리더보드 구간·PB 성취를 평가한다 (RANK-008 A·B·D).
 *
 * <p>스냅샷 갱신과 성취 이벤트 publication 을 한 트랜잭션으로 묶는다. 같은 사용자의 평가가 겹치거나 거듭돼도
 * 이미 덮어쓴 스냅샷과 비교하므로 전이가 없고, 둘 중 하나만 커밋되는 일이 없어 알림이 두 번 나가거나 사라지지 않는다.
 *
 * <p>승급 연출(RANK-009)의 축하한 티어 갱신과 무음 신호 publication 도 같은 트랜잭션이다. 무음 신호는 이 경로(사용자
 * 행동)에서만 나간다 — 관리자 정정·배치는 {@link RatingSnapshotOverwriter} 가 맡고 신호를 내지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RatingAchievementEvaluator {

    private final AchievementSnapshotJpaRepository snapshotRepository;
    private final RatingSnapshotStateReader stateReader;
    private final AchievementTransitions transitions;
    private final RankAchievementProperties properties;
    private final TierCelebrationReconciler tierCelebrationReconciler;
    private final ApplicationEventPublisher eventPublisher;
    private final RankAchievementMetrics metrics;

    /**
     * 스냅샷 행 잠금이 첫 문장이다 — 같은 사용자의 평가 둘이 겹치면 나중 평가가 먼저 평가의 덮어쓴 값을 읽어
     * 전이 없이 끝난다. RC 는 잠금을 기다리는 동안 gap lock 을 넓히지 않기 위해서다. timeout 은 잠금 대기로 커넥션을
     * 쥐는 시간의 상한이다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED,
            timeoutString = "${limbing.rank.achievement.evaluation-timeout-seconds:5}")
    public void evaluate(Long userId) {
        Timer.Sample sample = Timer.start();
        try {
            AchievementSnapshotJpaEntity snapshot = snapshotRepository.ensureAndLock(userId);
            RatingSnapshotState current = stateReader.read(userId);
            if (properties.notifyEnabled()) {
                publishUnlocked(userId, snapshot, current);
            }
            publishCelebrationPending(userId, snapshot, current);
            snapshot.overwrite(current.ratingScore(), current.leaderboardRank(), current.pbScoreValue());
        } finally {
            sample.stop(metrics.evaluationTimer(EvaluationPath.RATING_NOTIFY));
        }
    }

    private void publishUnlocked(Long userId, AchievementSnapshotJpaEntity snapshot, RatingSnapshotState current) {
        AchievementBaseline baseline = new AchievementBaseline(snapshot.getRatingScore(),
                snapshot.getLeaderboardRank(), snapshot.getPbScoreValue());
        String occurrenceKey = userId + ":" + (snapshot.getAchievementSeq() + 1);
        List<RankAchievement> unlocked = transitions.unlocked(baseline, current, occurrenceKey);
        if (unlocked.isEmpty()) {
            return;
        }
        snapshot.nextAchievementSeq();
        eventPublisher.publishEvent(new RankAchievementsUnlockedEvent(userId, Instant.now(), unlocked));
        metrics.recordUnlocked(unlocked);
        log.info("[rank-achievement] unlocked: userId={}, occurrenceKey={}, kinds={}", userId, occurrenceKey,
                unlocked.stream().map(achievement -> achievement.getClass().getSimpleName()).toList());
    }

    /** 스냅샷을 덮어쓰기 전에 불러야 직전 점수가 남아 있다. */
    private void publishCelebrationPending(Long userId, AchievementSnapshotJpaEntity snapshot,
                                           RatingSnapshotState current) {
        tierCelebrationReconciler.applyRatingChange(snapshot, snapshot.getRatingScore(), current.ratingScore())
                .ifPresent(tier -> {
                    eventPublisher.publishEvent(new TierCelebrationPendingEvent(userId, tier));
                    log.info("[rank-celebration] pending: userId={}, tier={}", userId, tier);
                });
    }
}
