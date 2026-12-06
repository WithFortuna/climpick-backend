package com.limbing.limbing.rank.internal.leaderboard.service;

import java.math.BigDecimal;

/**
 * [DOMAIN] 리더보드(RANK-003) 모집단의 한 사람 — 레이팅 저장값만 담는다.
 *
 * <p>순위는 담지 않는다(모집단 안의 위치에서 파생한다). 닉네임·프로필·홈짐 같은 신원은 user 모듈의 PUBLIC API 로
 * 따로 입힌다 — rank 는 user 의 엔티티를 읽지 않는다.
 */
public record LeaderboardEntry(Long userId, BigDecimal ratingScore, int ratingSampleCount) {
}
