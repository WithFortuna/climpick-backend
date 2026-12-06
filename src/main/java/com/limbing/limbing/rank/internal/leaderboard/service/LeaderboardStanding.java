package com.limbing.limbing.rank.internal.leaderboard.service;

/**
 * [DOMAIN] 리더보드 모집단 안에서 한 레이팅이 서는 자리 (RANK-003).
 *
 * @param higherCount         이 레이팅보다 높은 인원
 * @param sameTierHigherCount 같은 티어 구간 안에서 이 레이팅보다 높은 인원
 */
public record LeaderboardStanding(long total, long higherCount, long sameTierTotal, long sameTierHigherCount) {

    /** SQL {@code RANK()} 와 같다 — 동점자는 서로를 앞질러 세지 않는다. */
    public long rank() {
        return higherCount + 1;
    }

    public long sameTierRank() {
        return sameTierHigherCount + 1;
    }
}
