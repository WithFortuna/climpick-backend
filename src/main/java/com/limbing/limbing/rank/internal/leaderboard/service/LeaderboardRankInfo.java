package com.limbing.limbing.rank.internal.leaderboard.service;

/**
 * [INTERNAL] 리더보드(RANK-003) 내 순위.
 *
 * <p>순위는 SQL {@code RANK()} 규칙이다 — {@code 1 + (나보다 레이팅이 높은 인원)}. 같은 랭크대는 디비전과 무관한
 * 티어 구간 {@code [티어 하한, 다음 티어 하한)} 안에서 같은 규칙으로 센다.
 *
 * @param total         리더보드 전체 인원(ACTIVE 이며 레이팅이 산출된 사용자)
 * @param sameTierTotal 같은 랭크대 인원
 */
public record LeaderboardRankInfo(long rank, long sameTierRank, long total, long sameTierTotal) {
}
