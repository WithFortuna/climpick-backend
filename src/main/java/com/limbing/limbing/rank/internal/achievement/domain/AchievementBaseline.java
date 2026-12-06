package com.limbing.limbing.rank.internal.achievement.domain;

import java.math.BigDecimal;

/**
 * [DOMAIN] 직전 평가가 남긴 성취 스냅샷 값. 판정은 "스냅샷 &lt; 현재" 일 때만 성취로 본다 (RANK-008).
 *
 * <p>모든 값이 null 이면 아직 아무것도 달성하지 않은 상태다 — 신규 사용자의 첫 승급·첫 PB 가 여기서 나온다(AC8).
 */
public record AchievementBaseline(BigDecimal ratingScore, Long leaderboardRank, Integer pbScoreValue) {

    public static AchievementBaseline empty() {
        return new AchievementBaseline(null, null, null);
    }
}
