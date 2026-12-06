package com.limbing.limbing.rank.internal.achievement.event;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.DifficultyNaming;
import com.limbing.limbing.gym.GymApi;
import com.limbing.limbing.gym.GymDifficultyInfo;
import com.limbing.limbing.gym.GymInfo;
import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.EvaluationPath;
import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;
import com.limbing.limbing.rank.internal.config.RankAchievementProperties;
import com.limbing.limbing.rank.internal.segment.service.SegmentAchievementEvaluator;
import com.limbing.limbing.rank.internal.segment.service.SegmentAchievementScope;
import com.limbing.limbing.record.RecordPublishedEvent;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 영상 있는 기록이 공개되면 그 암장의 세그먼트 보드 TOP3 진입을 평가한다 (RANK-008 C).
 *
 * <p>커밋 이후 평가 풀에서 돈다. 트랜잭션을 열지 않는다 — 평가 트랜잭션의 첫 문장이 스코프 잠금이어야 하므로
 * 암장·시간대·확정 난이도 조회는 여기서 끝내고 평가기에 넘긴다.
 *
 * <p>실패는 남기고 다시 던진다. publication 이 미완료로 남아 재발행 스케줄러가 다시 평가한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RecordPublishedAchievementListener {

    private final SegmentAchievementEvaluator segmentAchievementEvaluator;
    private final RankAchievementProperties rankAchievementProperties;
    private final RankAchievementMetrics rankAchievementMetrics;
    private final GymApi gymApi;
    private final ClassificationApi classificationApi;
    private final UserApi userApi;

    @Async(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    @TransactionalEventListener
    public void handle(RecordPublishedEvent event) {
        if (!rankAchievementProperties.notifyEnabled()) {
            return;
        }
        try {
            evaluate(event);
        } catch (RuntimeException e) {
            log.error("[rank-achievement] segment evaluation failed: recordId={}, userId={}, gymId={}",
                    event.recordId(), event.ownerId(), event.gymId(), e);
            throw e;
        }
    }

    /** 비활성 암장은 세그먼트 보드가 없다(404) — 판정할 보드가 없으므로 건너뛴다. */
    private void evaluate(RecordPublishedEvent event) {
        GymInfo gym = gymApi.getGymInfos(List.of(event.gymId())).get(event.gymId());
        if (gym == null) {
            return;
        }
        LocalDate today = LocalDate.now(userApi.getTimeZone(event.ownerId()));
        Optional<GymDifficultyInfo> championDifficulty = confirmedDifficultyOf(event);
        List<SegmentAchievementScope> scopes = SegmentAchievementScope.forPublishedRecord(today,
                event.climbDate(), championDifficulty.map(GymDifficultyInfo::gymDifficultyId).orElse(null));
        if (scopes.isEmpty()) {
            return;
        }
        DifficultyNaming championNaming = championDifficulty.map(GymDifficultyInfo::naming).orElse(null);
        List<RankAchievement> unlocked = List.copyOf(rankAchievementMetrics.evaluationTimer(EvaluationPath.SEGMENT).record(() ->
                segmentAchievementEvaluator.evaluate(event.ownerId(), event.gymId(), gym.name(), championNaming,
                        scopes)));
        rankAchievementMetrics.recordUnlocked(unlocked);
        if (!unlocked.isEmpty()) {
            log.info("[rank-achievement] unlocked: userId={}, recordId={}, segmentTop3={}", event.ownerId(),
                    event.recordId(), unlocked.size());
        }
    }

    /**
     * Champion 은 이 암장의 확정된 난이도 보드만 있다. 검수 대기·비활성 난이도의 기록은 보드에 나오지 않으므로
     * 판정하지 않는다({@code ChampionDifficultySelector} 의 축과 같은 조건).
     */
    private Optional<GymDifficultyInfo> confirmedDifficultyOf(RecordPublishedEvent event) {
        if (event.gymDifficultyId() == null) {
            return Optional.empty();
        }
        return classificationApi.getConfirmedDifficulties(event.gymId()).stream()
                .filter(info -> event.gymDifficultyId().equals(info.gymDifficultyId()))
                .findFirst();
    }
}
