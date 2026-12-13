package com.limbing.limbing.rank.internal.support;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.record.HomeGymApi;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserSummaryInfo;
import com.limbing.limbing.user.UserTierInfo;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 순위가 매겨진 사용자 목록에 신원(닉네임·프로필·홈짐·티어)을 입히고 차단 관계를 가린다.
 *
 * <p>순위·점수는 보는 사람과 무관해 캐시하고, 차단 마스킹은 보는 사람마다 다르므로 캐시 밖에서 여기서 입힌다.
 * ACTIVE 가 아닌 사용자는 신원 조회에서 빠지므로 결과 행에서도 빠진다(10.1 ⑥).
 */
@Component
@RequiredArgsConstructor
public class RankRowAssembler {

    private final UserApi userApi;
    private final UserRatingQueryService userRatingQueryService;
    private final ClassificationApi classificationApi;
    private final HomeGymApi homeGymApi;

    /**
     * @param withTier 세그먼트 보드처럼 티어 배지를 붙이지 않는 보드(10.1 ⑩)는 false — 티어 조회를 건너뛴다
     * @return ACTIVE 사용자만, 입력 순서를 유지한 맵
     */
    @Transactional(readOnly = true)
    public Map<Long, RankIdentity> identities(Long viewerId, Collection<Long> userIds, boolean withTier) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        List<UserSummaryInfo> summaries = userApi.getActiveUserSummaries(userIds);
        Map<Long, UserTierInfo> tiers = withTier ? userRatingQueryService.getTiers(userIds) : Map.of();
        // 홈짐은 프로필 홈짐 카드와 같은 규칙(USER-008 ②) — 지정이 없거나 비활성이면 완등 기록이 가장 많은 활성 암장.
        Map<Long, Long> homeGymIds = homeGymApi.resolveHomeGymIds(userIds);
        Map<Long, String> homeGymNames = classificationApi.getGymNames(
                homeGymIds.values().stream().distinct().toList());
        Set<Long> blocked = userApi.getBlockedUserIdsEitherDirection(viewerId);
        Map<Long, UserSummaryInfo> byUserId = summaries.stream()
                .collect(Collectors.toMap(UserSummaryInfo::userId, Function.identity()));

        Map<Long, RankIdentity> identities = new LinkedHashMap<>();
        for (Long userId : userIds) {
            UserSummaryInfo summary = byUserId.get(userId);
            if (summary == null) {
                continue;
            }
            boolean hidden = !userId.equals(viewerId) && blocked.contains(userId);
            identities.put(userId, hidden
                    ? new RankIdentity(userId, null, null, null, null, true)
                    : new RankIdentity(userId, summary.nickname(), summary.profileUrl(),
                            homeGymIds.containsKey(userId) ? homeGymNames.get(homeGymIds.get(userId)) : null,
                            RankTierResponse.from(tiers.get(userId)), false));
        }
        return identities;
    }

    /** 레이팅 보드(톺아보기) 행. 행의 레이팅은 창 안 표본 전부를 합산한 값이라 상한이 없다. */
    @Transactional(readOnly = true)
    public List<RankRowResponse> assembleUncappedRatingRows(Long viewerId, List<RankedUser> rankedUsers) {
        return uncappedRatingRows(rankedUsers, identities(viewerId,
                rankedUsers.stream().map(RankedUser::userId).toList(), true));
    }

    /**
     * 이미 조회한 신원으로 행을 만든다. 페이지 행과 내 카드의 신원을 한 번에 읽으려는 호출부용이다.
     * 신원 맵에 없는(ACTIVE 가 아닌) 사용자의 행은 뺀다.
     */
    public List<RankRowResponse> uncappedRatingRows(List<RankedUser> rankedUsers,
            Map<Long, RankIdentity> identities) {
        return rankedUsers.stream()
                .filter(rankedUser -> identities.containsKey(rankedUser.userId()))
                .map(rankedUser -> RankRowResponse.of(rankedUser, identities.get(rankedUser.userId()),
                        RankRatingResponse.uncapped(rankedUser.score(), rankedUser.sampleCount())))
                .toList();
    }
}
