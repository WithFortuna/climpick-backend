package com.limbing.limbing.rank.internal.leaderboard.dto;

import java.util.List;

/**
 * [INTERNAL] 보는 사람과 무관한 리더보드 한 페이지. 캐시 단위다 — 차단 마스킹과 {@code me} 는 이 위에 입힌다.
 *
 * @param rows 차단 마스킹 전의 행
 */
public record LeaderboardPageSnapshot(
        List<LeaderboardRowResponse> rows,
        String nextCursor,
        boolean hasNext,
        long total
) {
}
