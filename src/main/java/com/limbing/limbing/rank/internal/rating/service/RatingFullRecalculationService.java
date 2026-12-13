package com.limbing.limbing.rank.internal.rating.service;

import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.AppliedMode;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotSynchronizer;
import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;
import com.limbing.limbing.rank.internal.rating.repository.RatingQueryRepository;
import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/**
 * [INTERNAL] 전 사용자 레이팅 재계산. 관리자가 수동으로 트리거한다.
 *
 * <p>[왜 필요한가] 레이팅 저장소를 {@code user_stats} 에서 {@code rank_user_ratings} 로 옮기는 배포는 Blue-Green 이라
 * 두 버전이 겹친다. 그동안 이전 인스턴스가 쓴 레이팅·version 은 새 테이블로 오지 않으므로, 이전 인스턴스가 완전히
 * 내려간 뒤 한 번 돌려 맞춘다. 재계산은 멱등이고 version 비교로 보호되므로 이벤트 경로와 동시에 돌아도 안전하다.
 *
 * <p>이전 버전이 남긴 이벤트 행 정리({@link #discardLegacyPublications})는 재계산과 떼어 둔다 — 그 행이
 * 남아 있으면 실패 이벤트 재발행이 모든 모듈에서 막히므로, 오래 걸리는 재계산을 기다리지 않고 먼저 지워야 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RatingFullRecalculationService {

    /**
     * 이동 전 패키지의 레이팅 이벤트 타입. 클래스가 사라져 재발행이 역직렬화에서 실패한다. 실패 행 조회는 오래된
     * 순으로 개수를 자른 뒤에 타입을 거르므로, 이 행이 쌓이면 다른 모듈의 실패 이벤트까지 재발행되지 못한다.
     * 대상 사용자는 전체 재계산이 덮으므로 지워도 잃는 것이 없다.
     */
    private static final List<String> LEGACY_EVENT_TYPES = List.of(
            "com.limbing.limbing.record.internal.event.rating.RatingPopulationChangedEvent",
            "com.limbing.limbing.record.internal.event.rating.RatingScoreChangedEvent");

    private static final String DISCARD_LEGACY_PUBLICATIONS_SQL = """
            DELETE FROM EVENT_PUBLICATION
            WHERE COMPLETION_DATE IS NULL
              AND EVENT_TYPE IN (?, ?)
            """;

    /**
     * 성취 평가 리스너가 {@code @TransactionalEventListener} 이던 때 남은 미완료 행. 지금 리스너는 publication 을 남기지
     * 않는 {@code @EventListener} 라 재발행이 대상 리스너를 찾지 못하고 매 주기 실패로 남는다 — 위와 같은 이유로 다른
     * 모듈의 재발행을 막는다. 평가는 best-effort 라 지워도 된다. 이벤트 타입은 그대로라 리스너 id 로 고른다.
     */
    private static final String DISCARD_LEGACY_ACHIEVEMENT_PUBLICATIONS_SQL = """
            DELETE FROM EVENT_PUBLICATION
            WHERE COMPLETION_DATE IS NULL
              AND LISTENER_ID LIKE '%.rank.internal.achievement.event.RatingAppliedListener.handle(%'
            """;

    private final UserRatingJpaRepository userRatingJpaRepository;
    private final RatingQueryRepository ratingQueryRepository;
    private final RatingVersionService ratingVersionService;
    private final RatingRefreshService ratingRefreshService;
    private final RatingSnapshotSynchronizer ratingSnapshotSynchronizer;
    private final RankAchievementMetrics rankAchievementMetrics;
    private final JdbcTemplate jdbcTemplate;

    /** 사용자 수에 비례하는 작업이라 Blue-Green 두 인스턴스가 겹쳐 돌지 않게 분산 락으로 직렬화한다. */
    @SchedulerLock(name = "rating-full-recalculation", lockAtMostFor = "PT2H", lockAtLeastFor = "PT1M")
    public void recalculateAll() {
        List<Long> userIds = targets();
        int failed = 0;
        for (Long userId : userIds) {
            try {
                ratingVersionService.createIfAbsent(userId);
                if (ratingRefreshService.refresh(userId)) {
                    rankAchievementMetrics.recordApplied(AppliedMode.SILENT);
                }
            } catch (RuntimeException e) {
                // 한 사용자의 실패가 나머지를 막지 않게 한다. 다시 트리거하면 같은 대상을 다시 훑는다.
                failed++;
                log.error("[user-rating] full recalculation failed: userId={}", userId, e);
            }
        }
        log.info("[user-rating] full recalculation done: targets={}, failed={}", userIds.size(), failed);
        // 관리자 재계산은 알리지 않고 성취 스냅샷만 맞춘다(RANK-008). 모두의 레이팅이 바뀌어 순위도 모두 움직이므로
        // 반영 여부와 상관없이 대상 전원을, 순위가 정해진 루프 뒤에 맞춘다.
        ratingSnapshotSynchronizer.syncAll(userIds);
    }

    /** 이전 버전 인스턴스가 모두 내려간 뒤에만 부른다 — 살아 있는 동안에는 그쪽이 아직 이 행을 처리할 수 있다. */
    public int discardLegacyPublications() {
        int ratingEvents = jdbcTemplate.update(DISCARD_LEGACY_PUBLICATIONS_SQL, LEGACY_EVENT_TYPES.toArray());
        int achievementEvaluations = jdbcTemplate.update(DISCARD_LEGACY_ACHIEVEMENT_PUBLICATIONS_SQL);
        log.info("[user-rating] discarded legacy rating event publications: ratingEvents={}, achievementEvaluations={}",
                ratingEvents, achievementEvaluations);
        return ratingEvents + achievementEvaluations;
    }

    /**
     * 레이팅 행이 있는 사용자와 창 안에 기록이 있는 사용자의 합집합. 뒤쪽은 겹치는 동안 이전 인스턴스에서 처음
     * 기록을 올려 새 테이블에 행이 없는 사용자를 잡는다. 창 경계는 사용자 시간대를 모르는 단계라 하루 넓힌다.
     */
    private List<Long> targets() {
        LocalDate today = LocalDate.now(RatingFormula.WINDOW_ZONE);
        LocalDate windowStart = today.minusMonths(RatingFormula.WINDOW_MONTHS).minusDays(1);
        TreeSet<Long> userIds = new TreeSet<>(userRatingJpaRepository.findAllUserIds());
        userIds.addAll(ratingQueryRepository.findUserIdsWithRecordsBetween(windowStart, today.plusDays(1)));
        return List.copyOf(userIds);
    }
}
