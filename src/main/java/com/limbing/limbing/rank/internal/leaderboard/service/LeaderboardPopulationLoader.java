package com.limbing.limbing.rank.internal.leaderboard.service;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 리더보드 모집단 적재 (RANK-003). 레이팅 행은 rank 가 읽고, ACTIVE 판정은 user 모듈 API 에 묻는다(10.1 ⑥).
 *
 * <p>캐시하지 않는다 — 내 순위는 레이팅 저장값과 같은 시점이어야 한다(RANK-003 ⑧). 첫 페이지 캐시는 호출자가 결과
 * 위에 둔다.
 */
@Component
@RequiredArgsConstructor
class LeaderboardPopulationLoader {

    private final LoadRatedUserPort loadRatedUserPort;
    private final UserApi userApi;

    LeaderboardPopulation load() {
        List<LeaderboardEntry> rated = loadRatedUserPort.findAllRated();
        if (rated.isEmpty()) {
            return LeaderboardPopulation.empty();
        }
        Set<Long> activeUserIds = userApi.getActiveUserIds(rated.stream().map(LeaderboardEntry::userId).toList());
        return new LeaderboardPopulation(rated.stream()
                .filter(entry -> activeUserIds.contains(entry.userId()))
                .toList());
    }
}
