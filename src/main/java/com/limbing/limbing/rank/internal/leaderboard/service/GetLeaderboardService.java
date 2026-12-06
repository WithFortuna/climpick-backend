package com.limbing.limbing.rank.internal.leaderboard.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.record.HomeGymApi;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardHomeGymResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardMeResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardPageSnapshot;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardRatingResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardRowResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardScope;
import com.limbing.limbing.rank.internal.support.RankTierResponse;
import com.limbing.limbing.rank.internal.tier.TierBand;
import com.limbing.limbing.rank.internal.tier.TierRank;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.rank.internal.util.LeaderboardCursor;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserRatingInfo;
import com.limbing.limbing.user.UserResponse;
import com.limbing.limbing.user.UserSummaryInfo;

import lombok.RequiredArgsConstructor;

/**
 * 리더보드 목록 (RANK-003).
 *
 * <p>순위는 {@code rank_user_ratings.rating_score} 저장값을 그대로 정렬해 조회 시점에 매기며 저장하지 않는다.
 * 모집단과 신원은 user 모듈의 PUBLIC API 로만 묻는다 — rank 는 user 의 엔티티를 조인하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class GetLeaderboardService implements GetLeaderboardUseCase {

    private static final int MIN_SIZE = 1;
    private static final int MAX_SIZE = 50;
    private static final String CACHE_KEY_PREFIX = "rank:leaderboard:";
    private static final String ALL_TIERS = "-";

    private final UserApi userApi;
    private final ClassificationApi classificationApi;
    private final HomeGymApi homeGymApi;
    private final UserRatingQueryService userRatingQueryService;
    private final LeaderboardPopulationLoader leaderboardPopulationLoader;
    private final LeaderboardCachePort leaderboardCachePort;
    private final TierResolver tierResolver;

    @Override
    public LeaderboardResponse getLeaderboard(Long viewerId, String scope, String cursor, int size) {
        LeaderboardScope leaderboardScope = LeaderboardScope.parse(scope);
        int pageSize = Math.min(MAX_SIZE, Math.max(MIN_SIZE, size));
        LeaderboardCursor decodedCursor = LeaderboardCursor.decode(cursor).orElseGet(LeaderboardCursor::first);

        UserResponse viewer = userApi.getUsersByIds(List.of(viewerId)).stream()
                .findFirst()
                .orElseThrow(() -> new BusinessException(RankErrorType.USER_NOT_FOUND));
        UserRatingInfo viewerRating = userRatingQueryService.getRating(viewerId);
        LeaderboardPopulation population = leaderboardPopulationLoader.load();
        boolean viewerRanked = viewerRating.tier() != null && population.contains(viewerId);
        if (leaderboardScope == LeaderboardScope.SAME_TIER && !viewerRanked) {
            throw new BusinessException(RankErrorType.RANK_UNRANKED);
        }

        TierBand tierBand = leaderboardScope == LeaderboardScope.SAME_TIER
                ? tierResolver.tierBandOf(viewerRating.score())
                : null;
        LeaderboardPageSnapshot page = decodedCursor.isFirst()
                ? leaderboardCachePort.getOrLoad(cacheKey(leaderboardScope, tierBand, pageSize),
                        LeaderboardPageSnapshot.class, () -> loadPage(population, tierBand, decodedCursor, pageSize))
                : loadPage(population, tierBand, decodedCursor, pageSize);

        LeaderboardMeResponse me = toMe(population, viewer, viewerRating, viewerRanked);
        return new LeaderboardResponse(me, maskBlocked(viewerId, page.rows()), page.nextCursor(), page.hasNext(),
                page.total());
    }

    /** 첫 페이지는 전체 1개, 같은 랭크대는 티어별로 캐시한다(RANK-003 ⑧). 크기가 다르면 다른 페이지다. */
    private static String cacheKey(LeaderboardScope scope, TierBand tierBand, int pageSize) {
        String tier = tierBand == null ? ALL_TIERS : tierBand.tier().name();
        return CACHE_KEY_PREFIX + scope.name() + ":" + tier + ":" + pageSize;
    }

    private LeaderboardPageSnapshot loadPage(LeaderboardPopulation population, TierBand tierBand,
            LeaderboardCursor cursor, int pageSize) {
        // hasNext 판정을 위해 요청 크기보다 1건 더 자른다.
        List<LeaderboardEntry> fetched = population.page(tierBand, cursor.lastScore(), cursor.lastUserId(),
                pageSize + 1);
        boolean hasNext = fetched.size() > pageSize;
        List<LeaderboardEntry> entries = hasNext ? fetched.subList(0, pageSize) : fetched;
        long total = population.count(tierBand);
        if (entries.isEmpty()) {
            return new LeaderboardPageSnapshot(List.of(), null, false, total);
        }

        // 신원은 이 페이지 행만 묻는다 — 모집단 전체의 프로필을 읽지 않는다.
        Map<Long, UserSummaryInfo> summaries = userApi.getActiveUserSummaries(
                        entries.stream().map(LeaderboardEntry::userId).toList()).stream()
                .collect(Collectors.toMap(UserSummaryInfo::userId, Function.identity()));
        Map<Long, String> homeGymNames = homeGymNamesOf(summaries.keySet());
        List<LeaderboardRowResponse> rows = rankRows(population, tierBand, entries, summaries, homeGymNames);
        LeaderboardEntry last = entries.get(entries.size() - 1);
        String nextCursor = hasNext ? LeaderboardCursor.encode(last.ratingScore(), last.userId()) : null;
        return new LeaderboardPageSnapshot(rows, nextCursor, hasNext, total);
    }

    /**
     * SQL {@code RANK()} 규칙(1, 2, 2, 4)을 페이지 안에서 잇는다.
     *
     * <p>첫 행의 "순위"가 아니라 "앞선 인원"에서 출발한다. 페이지가 동점 무리 한가운데서 시작하면(이전 페이지에
     * 같은 점수가 남아 있으면) 첫 행 순위에 페이지 내 순번을 더하는 방식은 뒤따르는 행의 순위를 그 무리의 앞 페이지
     * 인원만큼 적게 센다. 정렬 순서상 위치는 페이지가 이어져 있는 한 정확하고, 점수가 바뀌는 행의 순위가 곧 그 위치다.
     */
    private List<LeaderboardRowResponse> rankRows(LeaderboardPopulation population, TierBand tierBand,
            List<LeaderboardEntry> entries, Map<Long, UserSummaryInfo> summaries, Map<Long, String> homeGymNames) {
        LeaderboardEntry first = entries.get(0);
        long ahead = population.countAhead(tierBand, first.ratingScore(), first.userId());
        long firstRank = population.countHigher(tierBand, first.ratingScore()) + 1;

        List<LeaderboardRowResponse> rows = new ArrayList<>(entries.size());
        BigDecimal previousScore = null;
        long currentRank = firstRank;
        for (int index = 0; index < entries.size(); index++) {
            LeaderboardEntry entry = entries.get(index);
            if (previousScore != null && entry.ratingScore().compareTo(previousScore) != 0) {
                currentRank = ahead + index + 1;
            }
            previousScore = entry.ratingScore();
            rows.add(toRow(currentRank, entry, summaries.get(entry.userId()), homeGymNames.get(entry.userId())));
        }
        return rows;
    }

    /** 모집단을 거른 직후라 신원이 비는 일은 없지만, 그 사이 탈퇴했다면 신원 없이 순위·레이팅만 낸다. */
    private LeaderboardRowResponse toRow(long rank, LeaderboardEntry entry, UserSummaryInfo summary,
            String homeGymName) {
        TierRank tier = tierResolver.resolve(entry.ratingScore(), entry.ratingSampleCount());
        return new LeaderboardRowResponse(rank, entry.userId(), summary == null ? null : summary.nickname(),
                summary == null ? null : summary.profileUrl(), homeGymName,
                RankTierResponse.from(tier),
                LeaderboardRatingResponse.of(entry.ratingScore(), entry.ratingSampleCount()), false);
    }

    /** 내 행은 가리지 않는다 — 차단 목록에 내가 들어갈 일은 없지만 캐시한 행을 그대로 쓰는 경로라 명시한다. */
    private List<LeaderboardRowResponse> maskBlocked(Long viewerId, List<LeaderboardRowResponse> rows) {
        if (rows.isEmpty()) {
            return rows;
        }
        Set<Long> blocked = userApi.getBlockedUserIdsEitherDirection(viewerId);
        if (blocked.isEmpty()) {
            return rows;
        }
        return rows.stream()
                .map(row -> blocked.contains(row.userId()) && !row.userId().equals(viewerId) ? row.masked() : row)
                .toList();
    }

    /** {@code me} 는 캐시하지 않는다(RANK-003 ⑧) — 순위가 레이팅 저장값과 같은 시점이어야 한다. */
    private LeaderboardMeResponse toMe(LeaderboardPopulation population, UserResponse viewer,
            UserRatingInfo viewerRating, boolean viewerRanked) {
        Long rank = null;
        Long sameTierRank = null;
        if (viewerRanked) {
            LeaderboardStanding standing = population.standing(viewerRating.score(),
                    tierResolver.tierBandOf(viewerRating.score()));
            rank = standing.rank();
            sameTierRank = standing.sameTierRank();
        }
        return new LeaderboardMeResponse(viewer.id(), viewer.nickname(), viewer.profileUrl(),
                homeGymOf(homeGymApi.resolveHomeGymIds(List.of(viewer.id())).get(viewer.id())),
                viewerRanked ? RankTierResponse.from(viewerRating.tier()) : null,
                viewerRanked
                        ? LeaderboardRatingResponse.of(viewerRating.score(), viewerRating.sampleCount())
                        : LeaderboardRatingResponse.of(null, 0),
                rank, sameTierRank);
    }

    /**
     * 사용자 → 홈짐 이름. 홈짐은 프로필 홈짐 카드와 같은 규칙(USER-008 ②)으로 해석한다 — 지정이 없거나 비활성이면
     * 완등 기록이 가장 많은 활성 암장이다. 내 카드({@link #homeGymOf})도 같은 해석을 써야 내 카드와 내 행이 같다.
     */
    private Map<Long, String> homeGymNamesOf(Collection<Long> userIds) {
        Map<Long, Long> homeGymIds = homeGymApi.resolveHomeGymIds(userIds);
        Map<Long, String> gymNames = classificationApi.getGymNames(homeGymIds.values().stream().distinct().toList());
        Map<Long, String> homeGymNames = new HashMap<>();
        homeGymIds.forEach((userId, gymId) -> {
            String name = gymNames.get(gymId);
            if (name != null) {
                homeGymNames.put(userId, name);
            }
        });
        return homeGymNames;
    }

    /** {@code homeGymId} 는 {@link HomeGymApi} 로 해석한 값이다. 목록 행({@link #homeGymNamesOf})과 같은 규칙이다. */
    private LeaderboardHomeGymResponse homeGymOf(Long homeGymId) {
        if (homeGymId == null) {
            return null;
        }
        String name = classificationApi.getGymNames(List.of(homeGymId)).get(homeGymId);
        return name == null ? null : new LeaderboardHomeGymResponse(homeGymId, name);
    }
}
