package com.limbing.limbing.rank.internal.leaderboard.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 레이팅이 산출된 사용자(레이팅 있음 ∧ 표본 1 개 이상)를 {@code rating_score DESC, user_id ASC} 로 전부 읽는다.
 *
 * <p>모집단 조건은 {@code TierResolver.resolve} 가 언랭크로 판정하지 않는 조건과 같다. 두 판정이 갈리면 프로필에는
 * 티어가 있는데 리더보드에는 없는 사용자가 생긴다. 계정 상태(ACTIVE)는 여기서 보지 않는다 — user 모듈 API 로 거른다.
 */
public interface LoadRatedUserPort {

    List<LeaderboardEntry> findAllRated();

    /**
     * {@code ratingScore} 보다 점수가 높은 레이팅 보유자를 같은 정렬로 키셋 커서 뒤에서 {@code limit} 명까지 읽는다.
     * {@code afterScore}·{@code afterUserId} 가 null 이면 처음부터다.
     */
    List<LeaderboardEntry> findRatedAbove(BigDecimal ratingScore, BigDecimal afterScore, Long afterUserId, int limit);
}
