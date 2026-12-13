package com.limbing.limbing.rank.internal.achievement.service;

import java.util.Collection;

import org.springframework.stereotype.Service;

import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 배치·관리자 정정이 바꾼 레이팅을 성취 스냅샷에 알림 없이 반영한다 (RANK-008 AC9). best-effort 다.
 *
 * <p>시스템이 바꾼 레이팅이라는 걸 아는 호출자가 직접 부른다. 성취 평가 풀을 거치지 않고 호출 스레드에서 돌기 때문에
 * 사용자 수만큼 덮어쓰기가 쏟아져도 큐가 넘쳐 버려지는 일이 없다.
 *
 * <p>실패는 던지지 않는다. 레이팅은 이미 반영됐고 재시도도 하지 않는다. 동기화를 놓친 사용자는 다음 행동의 평가가
 * 시스템이 바꾼 몫까지 함께 알릴 수 있는데, 그건 감수한다 — 막아야 하는 건 배치로 생기는 대량 거짓 알림이고,
 * 그건 호출 스레드에서 돌아 버려지지 않는 것으로 막는다.
 *
 * <p>트랜잭션을 열지 않는다. {@link RatingSnapshotOverwriter} 의 트랜잭션 프록시 밖에서 잡아야 커밋 시점
 * timeout·rollback-only 까지 잡힌다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RatingSnapshotSynchronizer {

    private final RatingSnapshotOverwriter ratingSnapshotOverwriter;
    private final RankAchievementMetrics rankAchievementMetrics;

    /** 한 사용자의 스냅샷을 맞춘다. */
    public void sync(Long userId) {
        try {
            ratingSnapshotOverwriter.overwrite(userId);
        } catch (RuntimeException e) {
            rankAchievementMetrics.recordSilentFailure();
            log.warn("[rank-achievement] silent snapshot overwrite failed: userId={}", userId, e);
        }
    }

    /**
     * 배치가 모든 사용자를 반영한 <b>뒤에</b> 부른다. 순위는 모두의 레이팅이 바뀐 뒤에야 정해지므로, 루프 도중에
     * 맞추면 먼저 처리된 사용자의 스냅샷에 중간 순위가 남는다. 한 사용자의 실패가 나머지를 막지 않는다.
     */
    public void syncAll(Collection<Long> userIds) {
        userIds.forEach(this::sync);
        log.info("[rank-achievement] silent snapshot sync done: targets={}", userIds.size());
    }
}
