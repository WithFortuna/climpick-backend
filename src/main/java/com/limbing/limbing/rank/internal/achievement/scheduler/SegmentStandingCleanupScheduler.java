package com.limbing.limbing.rank.internal.achievement.scheduler;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.limbing.limbing.rank.internal.achievement.service.SegmentStandingCleanupService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/** [INTERNAL] 지난 기간의 세그먼트 TOP3 플래그 정리 배치 (RANK-008 C). */
@Slf4j
@Component
@RequiredArgsConstructor
class SegmentStandingCleanupScheduler {

    /**
     * 요청한 사용자가 없는 배치라 기준 시간대를 상수로 둔다(convention 10). 실행 시각(cron zone)과 같은 시간대여야
     * "오늘"이 하루 어긋나지 않는다. 사용자별 시간대 차이는 직전 기간을 남겨 흡수한다.
     */
    private static final String CLEANUP_ZONE = "Asia/Seoul";

    private final SegmentStandingCleanupService segmentStandingCleanupService;

    // 같은 행을 두 인스턴스가 함께 지우면 낭비이고 잠금이 겹친다 — 분산 락으로 직렬화.
    @Scheduled(cron = "${limbing.rank.achievement.segment-cleanup-cron:0 10 5 * * *}", zone = CLEANUP_ZONE)
    @SchedulerLock(name = "rank-segment-standing-cleanup", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5M")
    void deleteExpiredStandings() {
        LocalDate today = LocalDate.now(ZoneId.of(CLEANUP_ZONE));
        int deleted = segmentStandingCleanupService.deleteExpired(today);
        log.info("[rank-achievement] expired segment standings deleted: today={}, rows={}", today, deleted);
    }
}
