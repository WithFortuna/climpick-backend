package com.limbing.limbing.rank.internal.leaderboard.service;

import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardResponse;

public interface GetLeaderboardUseCase {

    LeaderboardResponse getLeaderboard(Long viewerId, String scope, String cursor, int size);
}
