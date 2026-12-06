package com.limbing.limbing.rank.internal.achievement.domain;

import java.math.BigDecimal;

/**
 * [DOMAIN] 성취 판정에 쓰는 사용자의 현재 상태 (RANK-008 A·B·D).
 *
 * <p>스냅샷 컬럼과 같은 표현을 쓴다 — 배포 백필(V110)과 런타임이 같은 값을 써야 배포 직후 거짓 알림이 나지 않는다.
 *
 * @param ratingScore     언랭크면 null
 * @param leaderboardRank 전체 리더보드 순위가 최대 구간 이하일 때만 값이 있다. 초과·언랭크·비ACTIVE 면 null
 * @param personalBest    영상 완등 중 통합 난이도가 매핑된 기록이 없으면 null
 */
public record RatingSnapshotState(BigDecimal ratingScore, Long leaderboardRank, PersonalBestScore personalBest) {

    public Integer pbScoreValue() {
        return personalBest == null ? null : personalBest.scoreValue();
    }
}
