package com.limbing.limbing.rank.internal.segment.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.DifficultyNaming;
import com.limbing.limbing.rank.RankAchievement;
import com.limbing.limbing.rank.RankAchievement.SegmentTop3Entered;
import com.limbing.limbing.rank.RankAchievementsUnlockedEvent;
import com.limbing.limbing.rank.internal.achievement.repository.SegmentScopeKey;
import com.limbing.limbing.rank.internal.achievement.repository.SegmentScopeLockJpaRepository;
import com.limbing.limbing.rank.internal.achievement.repository.SegmentStandingId;
import com.limbing.limbing.rank.internal.achievement.repository.SegmentStandingJpaEntity;
import com.limbing.limbing.rank.internal.achievement.repository.SegmentStandingJpaRepository;
import com.limbing.limbing.rank.internal.config.RankAchievementProperties;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionStandingsLoader;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentStanding;
import com.limbing.limbing.rank.internal.segment.service.kog.KogStandings;
import com.limbing.limbing.rank.internal.segment.service.kog.KogStandingsLoader;
import com.limbing.limbing.rank.internal.segment.service.pacepusher.PacePusherStandingsLoader;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 기록 공개 시 세그먼트 보드 TOP3 진입을 판정하고 플래그를 맞춘다 (RANK-008 C).
 *
 * <p>평가 풀 스레드의 최상위 트랜잭션이다. 스코프 잠금이 첫 문장이어야 한다 — 같은 암장·보드에 동시에 공개된 두
 * 기록의 평가가 서로의 플래그 변경을 못 본 채 순위를 읽으면, 둘 다 진입으로 판정하거나 밀려난 사람을 내리지 못한다.
 * READ COMMITTED 는 잠금을 얻은 뒤의 조회가 앞 평가의 커밋을 보게 하고, 존재하지 않는 키의 gap lock 을 줄인다.
 *
 * <p>timeout 은 잠금을 기다리며 커넥션을 쥐는 시간의 상한이다(Hikari 풀 10, InnoDB 기본 lock wait 50초).
 *
 * <p>성취 이벤트는 플래그 변경과 같은 트랜잭션에서 발행한다 — 플래그만 커밋되고 publication 이 빠지면 재평가해도
 * 이미 true 라 알림이 영영 나가지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SegmentAchievementEvaluator {

    private final KogStandingsLoader kogStandingsLoader;
    private final PacePusherStandingsLoader pacePusherStandingsLoader;
    private final ChampionStandingsLoader championStandingsLoader;
    private final SegmentScopeLockJpaRepository segmentScopeLockJpaRepository;
    private final SegmentStandingJpaRepository segmentStandingJpaRepository;
    private final RankAchievementProperties rankAchievementProperties;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * @param championNaming Champion 스코프의 난이도 표기(알림 문구용). Champion 스코프가 없으면 null 이다
     * @return 이번 평가에서 새로 진입한 보드. 없으면 빈 목록이고 이벤트도 발행하지 않는다
     */
    @Transactional(isolation = Isolation.READ_COMMITTED,
            timeoutString = "${limbing.rank.achievement.evaluation-timeout-seconds:5}")
    public List<SegmentTop3Entered> evaluate(Long userId, Long gymId, String gymName, DifficultyNaming championNaming,
            List<SegmentAchievementScope> scopes) {
        if (scopes.isEmpty()) {
            return List.of();
        }
        segmentScopeLockJpaRepository.lockScopes(scopes.stream().map(scope -> keyOf(gymId, scope)).toList());

        List<SegmentTop3Entered> achievements = new ArrayList<>();
        for (SegmentAchievementScope scope : scopes) {
            standingsOf(gymId, scope)
                    .filter(standings -> standings.size() >= rankAchievementProperties.segmentMinPopulation())
                    .flatMap(standings -> applyTransition(userId, gymId, gymName, championNaming, scope, standings))
                    .ifPresent(achievements::add);
        }
        if (!achievements.isEmpty()) {
            eventPublisher.publishEvent(new RankAchievementsUnlockedEvent(userId, Instant.now(),
                    List.<RankAchievement>copyOf(achievements)));
        }
        return List.copyOf(achievements);
    }

    /** KOG 는 통합 난이도 미매핑 암장에서 순위가 없다 — 판정하지 않고 플래그도 건드리지 않는다. */
    private Optional<List<? extends SegmentStanding>> standingsOf(Long gymId, SegmentAchievementScope scope) {
        return switch (scope.board()) {
            case KOG -> {
                KogStandings kog = kogStandingsLoader.freshStandings(gymId, scope.window());
                yield kog.available() ? Optional.of(kog.standings()) : Optional.empty();
            }
            case PACE_PUSHER -> Optional.of(
                    pacePusherStandingsLoader.freshStandings(gymId, scope.period(), scope.window()).standings());
            case CHAMPION -> Optional.of(
                    championStandingsLoader.freshStandings(gymId, scope.window(), scope.gymDifficultyId())
                            .standings());
        };
    }

    private Optional<SegmentTop3Entered> applyTransition(Long userId, Long gymId, String gymName,
            DifficultyNaming championNaming, SegmentAchievementScope scope, List<? extends SegmentStanding> standings) {
        SegmentScopeKey key = keyOf(gymId, scope);
        List<SegmentStandingJpaEntity> holders = segmentStandingJpaRepository.findTop3Holders(key);
        Set<Long> flaggedUserIds = holders.stream().map(SegmentStandingJpaEntity::getUserId)
                .collect(Collectors.toSet());
        SegmentTop3Transition transition = SegmentTop3Transition.evaluate(userId, standings, flaggedUserIds);

        holders.stream()
                .filter(holder -> transition.droppedUserIds().contains(holder.getUserId()))
                .forEach(SegmentStandingJpaEntity::leaveTop3);
        if (!transition.entered()) {
            return Optional.empty();
        }
        int enteredCount = enterTop3(key, userId);
        DifficultyNaming naming = scope.board() == SegmentBoard.CHAMPION ? championNaming : null;
        return Optional.of(new SegmentTop3Entered(occurrenceKey(userId, gymId, scope, enteredCount), gymId, gymName,
                scope.board().name(), scope.period().name(), scope.periodKey(), scope.gymDifficultyId(),
                naming == null ? null : naming.type(), naming == null ? null : naming.name(),
                transition.enteredRank()));
    }

    private int enterTop3(SegmentScopeKey key, Long userId) {
        return segmentStandingJpaRepository.findById(SegmentStandingId.of(key, userId))
                .map(SegmentStandingJpaEntity::enterTop3)
                .orElseGet(() -> segmentStandingJpaRepository.save(SegmentStandingJpaEntity.builder()
                        .scope(key)
                        .userId(userId)
                        .inTop3(true)
                        .enteredCount(1)
                        .build()).getEnteredCount());
    }

    /**
     * 알림 dedup 키의 원천이라 같은 진입은 재발행해도 같은 값이어야 한다. 진입 횟수를 넣어 이탈 뒤 재진입은 새 키가
     * 된다. 보드·기간은 한 글자로 줄여 최대 103자에 맞춘다(dedup_key 120자).
     */
    private static String occurrenceKey(Long userId, Long gymId, SegmentAchievementScope scope, int enteredCount) {
        return String.join(":", String.valueOf(userId), String.valueOf(gymId),
                String.valueOf(scope.board().code()), periodCode(scope.period()), scope.periodKey(),
                String.valueOf(scope.difficultyKey()), String.valueOf(enteredCount));
    }

    private static String periodCode(SegmentPeriod period) {
        return switch (period) {
            case MONTH -> "M";
            case YEAR -> "Y";
        };
    }

    private static SegmentScopeKey keyOf(Long gymId, SegmentAchievementScope scope) {
        return SegmentScopeKey.of(gymId, scope.board().name(), scope.period().name(), scope.periodKey(),
                scope.difficultyKey());
    }
}
