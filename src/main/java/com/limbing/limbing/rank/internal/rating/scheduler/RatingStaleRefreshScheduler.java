package com.limbing.limbing.rank.internal.rating.scheduler;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.limbing.limbing.common.monitoring.BatchRunGauges;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.AppliedMode;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotSynchronizer;
import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshService;
import com.limbing.limbing.rank.internal.rating.repository.RatingQueryRepository;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/**
 * [INTERNAL] 6 개월 창 밖으로 밀려나 stale 해진 레이팅을 다시 계산한다.
 *
 * <p>레이팅은 <b>아무 이벤트 없이도 시간이 지나면 어긋난다.</b> 창이 굴러가며 옛 기록이 밖으로
 * 밀려나는 순간에는 아무도 이벤트를 발행하지 않으므로, 이 배치가 없으면 앱을 안 켜는 사용자의
 * 레이팅은 영원히 옛 값으로 남는다.
 *
 * <p>version 을 올리지 않는다 — 모집단이 바뀐 게 아니라 시간이 흘렀을 뿐이다. 이벤트 경로와 똑같이
 * {@code refresh} 를 부르면 그 안에서 현재 version 읽기 → 계산 → 비교 후 반영이 그대로 일어난다.
 * 여기서 version 을 올리면 대상 사용자마다 {@code rank_user_ratings} 행에 락을 걸어 불필요한 경합이 생긴다.
 */
@Slf4j
@Component
public class RatingStaleRefreshScheduler {

    /**
     * stale 조회 날짜 기간을 하루가 아니라 7일로 하는 두 가지 이유.
     *
     * 1. 배포·장애로 배치가 하루 걸르면 그날 밀려난 사용자는 영원히 재계산되지 않는다.
     *
     * 2. 월말에는 stale이 되는 날짜가 2일 이상인 경우가 있다.
     *
     * <pre>
     *   2026-02-28 → 하한 2025-08-28
     *   2026-03-01 → 하한 2025-09-01   ← 4일 점프
     *     이날 밀려난 날짜: 08-28, 08-29, 08-30, 08-31 (2월에는 29~31일이 없어 하한이 될 기회가 없었다)
     *     windowEdge      : 08-31 하나뿐
     * </pre>
     *
     * 하루짜리 창이었다면 08-28~30 소유자는 그날 대상에서 빠지고 다음 날부터는 범위가 지나가버려
     * 영영 stale 로 남는다. 반대로 긴 달에서 짧은 달로 갈 때는 하한이 며칠 정체해 아무도 안
     * 밀려나는 날이 생기는데, 그때는 이미 처리한 날짜를 다시 훑을 뿐이라 무해하다.
     *
     * <p>재계산은 멱등이라 중복은 값에 영향을 주지 않는다.
     */
    private static final int LOOKBACK_DAYS = 7;

    private final RatingQueryRepository ratingQueryRepository;
    private final RatingRefreshService ratingRefreshService;
    private final RatingSnapshotSynchronizer ratingSnapshotSynchronizer;
    private final RankAchievementMetrics rankAchievementMetrics;

    // 배치 건강 상태 게이지. targets 는 시간 경과에 따른 정상 변동량이라 correctness 지표가 아니며 참고용이다.
    // failed(재계산 실패)와 last-success 경과시간이 실제 알림 대상이다.
    private final BatchRunGauges gauges;

    public RatingStaleRefreshScheduler(RatingQueryRepository ratingQueryRepository,
                                       RatingRefreshService ratingRefreshService,
                                       RatingSnapshotSynchronizer ratingSnapshotSynchronizer,
                                       RankAchievementMetrics rankAchievementMetrics,
                                       MeterRegistry meterRegistry) {
        this.ratingQueryRepository = ratingQueryRepository;
        this.ratingRefreshService = ratingRefreshService;
        this.ratingSnapshotSynchronizer = ratingSnapshotSynchronizer;
        this.rankAchievementMetrics = rankAchievementMetrics;
        this.gauges = BatchRunGauges.builder(meterRegistry, "rating.stale.refresh")
                .count("targets").count("failed")
                .build();
    }

    // TODO(WithFortuna): ratingRefreshService.refresh()를 비동기로 빼도 좋을듯.
    // 재계산은 멱등이지만 사용자 수에 비례하는 배치라 중복 실행이 낭비 — 분산 락으로 직렬화. 대상 증가 여지를 두고 1시간.
    @Scheduled(cron = "${record.rating.stale-refresh-cron:0 40 4 * * *}", zone = "Asia/Seoul")
    @SchedulerLock(name = "rating-stale-refresh", lockAtMostFor = "PT1H", lockAtLeastFor = "PT5M")
    public void refreshStaleRatings() {
        LocalDate windowEdge = LocalDate.now(RatingFormula.WINDOW_ZONE).minusMonths(RatingFormula.WINDOW_MONTHS).minusDays(1);
        BatchRunGauges.Run run = gauges.start();
        List<Long> userIds = ratingQueryRepository.findUserIdsWithRecordsBetween(
                windowEdge.minusDays(LOOKBACK_DAYS), windowEdge);

        int failed = 0;
        List<Long> applied = new ArrayList<>();
        for (Long userId : userIds) {
            try {
                if (ratingRefreshService.refresh(userId)) {
                    applied.add(userId);
                    rankAchievementMetrics.recordApplied(AppliedMode.SILENT);
                }
            } catch (RuntimeException e) {
                // 한 사용자의 실패가 나머지를 막지 않게 한다. 다음 실행이 같은 구간을 다시 훑는다.
                failed++;
                log.error("[user-rating] stale refresh failed: userId={}", userId, e);
            }
        }
        // 창이 밀려 생긴 변화는 사용자 행동이 아니라 알리지 않고 성취 스냅샷만 맞춘다(RANK-008 AC9). 순위는 모두가
        // 반영된 뒤에 정해지므로 루프가 끝난 뒤 한 번에 맞춘다. 대상이 아닌 사용자의 순위도 밀리지만 그건 맞추지 않는다 —
        // 그들의 다음 행동 평가가 그 몫까지 알릴 수 있고, 그건 감수한다.
        ratingSnapshotSynchronizer.syncAll(applied);

        run.count("targets", userIds.size()).count("failed", failed).complete();
        log.info("[user-rating] stale refresh done: windowEdge={}, targets={}, failed={}",
                windowEdge, userIds.size(), failed);
    }
}
