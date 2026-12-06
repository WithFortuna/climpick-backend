package com.limbing.limbing.rank;

import java.time.Instant;
import java.util.List;

/**
 * 한 평가에서 사용자가 새 랭크 성취를 1건 이상 달성했다 (RANK-008). 발행은 rank, 수신은 notification 이다.
 *
 * <p>rank 가 성취 스냅샷을 갱신한 트랜잭션 안에서 발행한다 — 스냅샷 갱신과 publication 이 함께 커밋되거나 함께
 * 롤백되어야 재발행·재평가가 알림을 두 번 만들지 않는다.
 *
 * @param evaluatedAt  평가 시각. 발행 → 푸시 지연 측정용이며 dedup 에 쓰지 않는다
 * @param achievements 1건 이상
 */
public record RankAchievementsUnlockedEvent(Long userId, Instant evaluatedAt, List<RankAchievement> achievements) {

    public RankAchievementsUnlockedEvent {
        achievements = List.copyOf(achievements);
    }
}
