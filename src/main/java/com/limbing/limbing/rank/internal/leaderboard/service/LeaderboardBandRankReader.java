package com.limbing.limbing.rank.internal.leaderboard.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 리더보드 구간 진입 판정용 전체 순위 (RANK-008 B). 순위가 최대 구간 이하일 때만 값을 낸다.
 *
 * <p>순위 정의는 {@link LeaderboardRankQueryService#getRank} 와 같다 — {@code 1 + (ACTIVE 이면서 점수가 더 높은 레이팅
 * 보유자 수)}. 다만 모집단 전체를 읽지 않고, 더 높은 보유자를 점수 내림차순 키셋으로 읽다가 ACTIVE 인원이 최대 구간에
 * 닿으면 멈춘다. 평가는 업로드마다 돌아 모집단 크기에 비례하는 비용을 피하기 위해서다.
 */
@Component
@RequiredArgsConstructor
public class LeaderboardBandRankReader {

    private final LoadRatedUserPort loadRatedUserPort;
    private final UserApi userApi;

    /**
     * @param ratingScore 언랭크면 null
     * @return 순위가 {@code maxBand} 이하일 때만 그 순위. 초과·언랭크·본인 비ACTIVE 면 null
     */
    public Long readRankWithin(Long userId, BigDecimal ratingScore, int maxBand) {
        if (ratingScore == null || !userApi.getActiveUserIds(List.of(userId)).contains(userId)) {
            return null;
        }
        long higherActive = 0;
        BigDecimal afterScore = null;
        Long afterUserId = null;
        while (true) {
            List<LeaderboardEntry> page = loadRatedUserPort.findRatedAbove(ratingScore, afterScore, afterUserId,
                    maxBand);
            if (page.isEmpty()) {
                break;
            }
            Set<Long> active = userApi.getActiveUserIds(page.stream().map(LeaderboardEntry::userId).toList());
            higherActive += page.stream().filter(entry -> active.contains(entry.userId())).count();
            if (higherActive >= maxBand) {
                return null;
            }
            if (page.size() < maxBand) {
                break;
            }
            LeaderboardEntry last = page.getLast();
            afterScore = last.ratingScore();
            afterUserId = last.userId();
        }
        return higherActive + 1;
    }
}
