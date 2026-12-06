package com.limbing.limbing.rank.internal.leaderboard.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

import com.limbing.limbing.rank.internal.tier.TierBand;

/**
 * [DOMAIN] 리더보드(RANK-003) 모집단 — ACTIVE 이며 레이팅이 산출된 사용자를 {@code rating_score DESC, user_id ASC}
 * 로 든다.
 *
 * <p>페이지·순위·인원을 전부 이 목록에서 센다. 키셋 페이지와 순위 카운트는 같은 모집단을 봐야 하는데, 계정 상태는
 * user 모듈 API 로만 알 수 있어 SQL 한 문장으로는 풀 수 없다. 레이팅 행은 사용자당 하나라 전부 들어도 작다.
 *
 * <p>{@code tierBand} 가 null 이면 전체 랭킹, 아니면 그 티어 구간(같은 랭크대)이다.
 */
public record LeaderboardPopulation(List<LeaderboardEntry> entries) {

    public static LeaderboardPopulation empty() {
        return new LeaderboardPopulation(List.of());
    }

    public boolean contains(Long userId) {
        return entries.stream().anyMatch(entry -> entry.userId().equals(userId));
    }

    /**
     * 커서 뒤의 행을 {@code limit} 개까지. {@code afterScore} 가 null 이면 처음부터다.
     * 키셋 {@code (rating_score DESC, user_id ASC)} 에서 커서 행보다 뒤는 점수가 낮거나, 같은 점수에서 ID 가 큰 행이다.
     */
    public List<LeaderboardEntry> page(TierBand tierBand, BigDecimal afterScore, Long afterUserId, int limit) {
        return inBand(tierBand).stream()
                .filter(entry -> afterScore == null || afterUserId == null
                        || entry.ratingScore().compareTo(afterScore) < 0
                        || (entry.ratingScore().compareTo(afterScore) == 0 && entry.userId() > afterUserId))
                .limit(limit)
                .toList();
    }

    public long count(TierBand tierBand) {
        return inBand(tierBand).size();
    }

    /** 이 레이팅보다 높은 인원. {@code 1 + 이 값} 이 SQL {@code RANK()} 순위다. */
    public long countHigher(TierBand tierBand, BigDecimal ratingScore) {
        return inBand(tierBand).stream()
                .filter(entry -> entry.ratingScore().compareTo(ratingScore) > 0)
                .count();
    }

    /** 정렬 순서에서 이 행보다 앞에 오는 인원 — 점수가 높거나, 같은 점수에서 {@code user_id} 가 작은 사람. */
    public long countAhead(TierBand tierBand, BigDecimal ratingScore, Long userId) {
        return inBand(tierBand).stream()
                .filter(entry -> entry.ratingScore().compareTo(ratingScore) > 0
                        || (entry.ratingScore().compareTo(ratingScore) == 0 && entry.userId() < userId))
                .count();
    }

    /** 모집단 안에서 {@code ratingScore} 의 자리. 같은 랭크대 인원은 {@code tierBand} 구간 안에서 센다. */
    public LeaderboardStanding standing(BigDecimal ratingScore, TierBand tierBand) {
        return new LeaderboardStanding(count(null), countHigher(null, ratingScore),
                count(tierBand), countHigher(tierBand, ratingScore));
    }

    /** 전체 랭킹은 구간 조건이 없다. 열린 끝(null)은 조건 없이 참이다. */
    private List<LeaderboardEntry> inBand(TierBand tierBand) {
        if (tierBand == null) {
            return entries;
        }
        return entries.stream()
                .filter(entry -> tierBand.floor() == null || entry.ratingScore().compareTo(tierBand.floor()) >= 0)
                .filter(entry -> tierBand.nextTierFloor() == null
                        || entry.ratingScore().compareTo(tierBand.nextTierFloor()) < 0)
                .toList();
    }

    public LeaderboardPopulation {
        entries = List.copyOf(Objects.requireNonNull(entries, "entries must not be null"));
    }
}
