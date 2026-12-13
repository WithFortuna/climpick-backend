package com.limbing.limbing.rank.internal.achievement.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.achievement.domain.RatingSnapshotState;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.EvaluationPath;
import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaEntity;
import com.limbing.limbing.rank.internal.achievement.repository.AchievementSnapshotJpaRepository;
import com.limbing.limbing.rank.internal.celebration.service.TierCelebrationReconciler;

import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 배치·관리자 경로의 레이팅 재계산 뒤 성취 스냅샷을 알림 없이 현재값으로 맞춘다 (RANK-008 AC9).
 *
 * <p>알리지 않아도 덮어써야 한다 — 그대로 두면 낡은 스냅샷이 다음 사용자 행동 평가에서 거짓 전이(배치가 내린 레이팅의
 * 재승급, 남의 하락으로 생긴 구간 진입)를 만든다.
 *
 * <p>승급 연출(RANK-009)의 축하한 티어도 함께 맞춘다. 단 무음 신호는 내지 않는다 — 전체 재계산이 수천 명에게 한꺼번에
 * FCM 을 쏘지 않게 하며, 관리자 정정으로 오른 사용자는 다음 앱 진입 조회에서 연출을 본다.
 *
 * <p>실패는 여기서 흡수하지 않는다. 트랜잭션 안에서 잡으면 rollback-only 표시나 커밋 시점 timeout 이 프록시 밖으로
 * 새어 나오므로, 트랜잭션이 없는 호출자({@link RatingSnapshotSynchronizer})가 감싸서 흡수한다.
 */
@Service
@RequiredArgsConstructor
public class RatingSnapshotOverwriter {

    private final AchievementSnapshotJpaRepository snapshotRepository;
    private final RatingSnapshotStateReader stateReader;
    private final TierCelebrationReconciler tierCelebrationReconciler;
    private final RankAchievementMetrics metrics;

    /** 잠금·격리 수준·timeout 의 이유는 {@link RatingAchievementEvaluator#evaluate} 와 같다. */
    @Transactional(isolation = Isolation.READ_COMMITTED,
            timeoutString = "${limbing.rank.achievement.evaluation-timeout-seconds:5}")
    public void overwrite(Long userId) {
        Timer.Sample sample = Timer.start();
        try {
            AchievementSnapshotJpaEntity snapshot = snapshotRepository.ensureAndLock(userId);
            RatingSnapshotState current = stateReader.read(userId);
            tierCelebrationReconciler.applyRatingChange(snapshot, snapshot.getRatingScore(), current.ratingScore());
            snapshot.overwrite(current.ratingScore(), current.leaderboardRank(), current.pbScoreValue());
        } finally {
            sample.stop(metrics.evaluationTimer(EvaluationPath.RATING_SILENT));
        }
    }
}
