package com.limbing.limbing.rank.internal.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardRankInfo;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardRankQueryService;
import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.support.rank.RankSeedSupport;
import com.limbing.limbing.user.IntRange;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserAttributeFilter;
import com.limbing.limbing.user.UserSummaryInfo;
import com.limbing.limbing.user.UserTierInfo;

/**
 * 랭크 보드가 쓰는 UserApi 확장 (RANK-003 내 순위, RANK-004 조건 필터).
 *
 * <p>테스트 DB 가 공유되므로 전체 모집단 크기에 기대지 않는다. 리더보드는 다른 테스트가 닿을 수 없는 높은 점수대로
 * 시드하고, 조건 필터는 시드한 사용자의 포함 여부만 본다.
 */
@DisplayName("랭크 모집단·순위·티어 조회 통합 테스트")
class UserApiRankIntegrationTest extends RankSeedSupport {

    private static final int CURRENT_UTC_YEAR = LocalDate.now(ZoneOffset.UTC).getYear();

    @Autowired
    private UserApi userApi;

    @Autowired
    private UserRatingQueryService userRatingQueryService;

    @Autowired
    private LeaderboardRankQueryService leaderboardRankQueryService;

    // --- filterUserIdsByAttributes ---------------------------------------------

    @Test
    @DisplayName("성별 조건은 해당 성별만 남기고 성별 미입력 사용자는 뺀다")
    void shouldKeepOnlyMatchingGender_whenGenderFilterApplied() {
        // given
        long male = insertUser(new Attributes("MALE", null, null, null, null));
        long female = insertUser(new Attributes("FEMALE", null, null, null, null));
        long unknown = insertUser();

        // when
        Set<Long> result = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter("MALE", null, null, null, null));

        // then
        assertThat(result).contains(male).doesNotContain(female, unknown);
    }

    @Test
    @DisplayName("나이 구간은 UTC 기준 연도 차로 판정하고 양 끝을 포함한다")
    void shouldMatchAgeBandInclusively_whenAgeFilterApplied() {
        // given
        long age20 = insertUser(new Attributes(null, null, null, CURRENT_UTC_YEAR - 20, null));
        long age29 = insertUser(new Attributes(null, null, null, CURRENT_UTC_YEAR - 29, null));
        long age19 = insertUser(new Attributes(null, null, null, CURRENT_UTC_YEAR - 19, null));
        long age30 = insertUser(new Attributes(null, null, null, CURRENT_UTC_YEAR - 30, null));
        long noBirthYear = insertUser();

        // when
        Set<Long> twenties = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter(null, new IntRange(20, 29), null, null, null));
        Set<Long> teens = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter(null, new IntRange(null, 19), null, null, null));

        // then
        assertThat(twenties).contains(age20, age29).doesNotContain(age19, age30, noBirthYear);
        assertThat(teens).contains(age19).doesNotContain(age20, noBirthYear);
    }

    @Test
    @DisplayName("체중과 키 구간은 양 끝을 포함하고 열린 끝은 한쪽만 본다")
    void shouldMatchWeightAndHeightBands_whenRangeFiltersApplied() {
        // given
        long weight66 = insertUser(new Attributes(null, null, null, null, 66));
        long weight75 = insertUser(new Attributes(null, null, null, null, 75));
        long weight65 = insertUser(new Attributes(null, null, null, null, 65));
        long weight76 = insertUser(new Attributes(null, null, null, null, 76));
        long height186 = insertUser(new Attributes(null, 186, null, null, null));
        long height185 = insertUser(new Attributes(null, 185, null, null, null));

        // when
        Set<Long> weightBand = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter(null, null, new IntRange(66, 75), null, null));
        Set<Long> tallBand = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter(null, null, null, new IntRange(186, null), null));

        // then
        assertThat(weightBand).contains(weight66, weight75).doesNotContain(weight65, weight76);
        assertThat(tallBand).contains(height186).doesNotContain(height185, weight66);
    }

    @Test
    @DisplayName("리치 조건은 리치 − 키(에이프 인덱스)로 판정하고 둘 중 하나라도 없으면 뺀다")
    void shouldMatchApeIndex_whenReachFilterApplied() {
        // given
        long zeroPlus2 = insertUser(new Attributes(null, 170, 172, null, null));
        long zeroMinus2 = insertUser(new Attributes(null, 170, 168, null, null));
        long plus3 = insertUser(new Attributes(null, 170, 173, null, null));
        long minus3 = insertUser(new Attributes(null, 170, 167, null, null));
        long reachOnly = insertUser(new Attributes(null, null, 172, null, null));
        long heightOnly = insertUser(new Attributes(null, 170, null, null, null));

        // when
        Set<Long> zero = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter(null, null, null, null, new IntRange(-2, 2)));
        Set<Long> plus = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter(null, null, null, null, new IntRange(3, null)));
        Set<Long> minus = userApi.filterUserIdsByAttributes(null,
                new UserAttributeFilter(null, null, null, null, new IntRange(null, -3)));

        // then
        assertThat(zero).contains(zeroPlus2, zeroMinus2).doesNotContain(plus3, minus3, reachOnly, heightOnly);
        assertThat(plus).contains(plus3).doesNotContain(zeroPlus2, reachOnly, heightOnly);
        assertThat(minus).contains(minus3).doesNotContain(zeroMinus2, heightOnly);
    }

    @Test
    @DisplayName("조건은 AND 로 걸리고 후보가 주어지면 후보 안에서만 고른다")
    void shouldApplyAllConditionsWithinCandidates_whenCandidatesGiven() {
        // given
        long both = insertUser(new Attributes("FEMALE", 160, 163, CURRENT_UTC_YEAR - 25, 55));
        long wrongGender = insertUser(new Attributes("MALE", 160, 163, CURRENT_UTC_YEAR - 25, 55));
        long notCandidate = insertUser(new Attributes("FEMALE", 160, 163, CURRENT_UTC_YEAR - 25, 55));
        UserAttributeFilter filter = new UserAttributeFilter("FEMALE", new IntRange(20, 29), new IntRange(null, 55),
                new IntRange(156, 165), new IntRange(3, null));

        // when
        Set<Long> result = userApi.filterUserIdsByAttributes(List.of(both, wrongGender), filter);

        // then
        assertThat(result).containsExactly(both);
        assertThat(result).doesNotContain(notCandidate);
    }

    @Test
    @DisplayName("조건이 없으면 후보 중 ACTIVE 사용자만 남고, 빈 후보면 결과도 비어 있다")
    void shouldKeepOnlyActiveCandidates_whenNoConditionApplied() {
        // given
        long active = insertUser();
        long withdrawn = insertUser();
        withdraw(withdrawn);

        // when
        Set<Long> result = userApi.filterUserIdsByAttributes(List.of(active, withdrawn), UserAttributeFilter.none());
        Set<Long> empty = userApi.filterUserIdsByAttributes(List.of(), UserAttributeFilter.none());

        // then
        assertThat(result).containsExactly(active);
        assertThat(empty).isEmpty();
    }

    @Test
    @DisplayName("켜진 조건의 내 속성이 모두 있어야 판정 가능하다")
    void shouldReportAttributePresence_whenHasAttributesForCalled() {
        // given
        long complete = insertUser(new Attributes("MALE", 175, 180, 1995, 70));
        long noReach = insertUser(new Attributes("MALE", 175, null, 1995, 70));
        UserAttributeFilter reachFilter = new UserAttributeFilter(null, null, null, null, new IntRange(3, null));
        UserAttributeFilter genderFilter = new UserAttributeFilter("MALE", null, null, null, null);

        // when & then
        assertThat(userApi.hasAttributesFor(complete, reachFilter)).isTrue();
        assertThat(userApi.hasAttributesFor(noReach, reachFilter)).isFalse();
        assertThat(userApi.hasAttributesFor(noReach, genderFilter)).isTrue();
        assertThat(userApi.hasAttributesFor(noReach, UserAttributeFilter.none())).isTrue();
    }

    // --- getLeaderboardRank ----------------------------------------------------

    @Test
    @DisplayName("레이팅이 같으면 같은 순위이고 다음 순위는 동순위 인원만큼 건너뛴다")
    void shouldAssignCompetitionRank_whenRatingsTie() {
        // given: 다른 테스트가 닿을 수 없는 점수대(MASTER 위쪽)로 시드한다
        long first = rankedUser("99000.0");
        long secondA = rankedUser("98000.0");
        long secondB = rankedUser("98000.0");
        long fourth = rankedUser("97000.0");

        // when
        LeaderboardRankInfo firstRank = leaderboardRankQueryService.getRank(first).orElseThrow();
        LeaderboardRankInfo secondARank = leaderboardRankQueryService.getRank(secondA).orElseThrow();
        LeaderboardRankInfo secondBRank = leaderboardRankQueryService.getRank(secondB).orElseThrow();
        LeaderboardRankInfo fourthRank = leaderboardRankQueryService.getRank(fourth).orElseThrow();

        // then
        assertThat(List.of(firstRank.rank(), secondARank.rank(), secondBRank.rank(), fourthRank.rank()))
                .containsExactly(1L, 2L, 2L, 4L);
        assertThat(List.of(firstRank.sameTierRank(), secondARank.sameTierRank(), fourthRank.sameTierRank()))
                .containsExactly(1L, 2L, 4L);
        assertThat(firstRank.total()).isEqualTo(fourthRank.total()).isGreaterThanOrEqualTo(4);
    }

    @Test
    @DisplayName("언랭크·탈퇴 사용자는 순위가 없고 모집단 인원에도 들지 않는다")
    void shouldExcludeUnrankedAndWithdrawn_whenCountingLeaderboard() {
        // given
        long ranked = rankedUser("96000.0");
        long lowSample = insertUser();
        insertRating(lowSample, "96500.0", 0);
        long unrated = insertUser();
        insertUnratedStat(unrated);
        long noStat = insertUser();
        long withdrawn = rankedUser("96900.0");
        long before = leaderboardRankQueryService.getRank(ranked).orElseThrow().total();
        withdraw(withdrawn);

        // when
        LeaderboardRankInfo rank = leaderboardRankQueryService.getRank(ranked).orElseThrow();

        // then
        assertThat(leaderboardRankQueryService.getRank(lowSample)).isEmpty();
        assertThat(leaderboardRankQueryService.getRank(unrated)).isEmpty();
        assertThat(leaderboardRankQueryService.getRank(noStat)).isEmpty();
        assertThat(leaderboardRankQueryService.getRank(withdrawn)).isEmpty();
        assertThat(rank.total()).isEqualTo(before - 1);
        assertThat(rank.rank()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 랭크대는 디비전과 무관한 티어 구간 안에서만 센다")
    void shouldCountSameTierWithinDivisionAgnosticBand_whenTierBoundary() {
        // given: GOLD = [600, 1500). 1499.9 위의 GOLD 점수는 DECIMAL(10,1) 로 존재할 수 없다
        long goldTopA = rankedUser("1499.9");
        long goldTopB = rankedUser("1499.9");
        long goldFloor = rankedUser("600.0");
        long emeraldFloor = rankedUser("1500.0");
        long silverTop = rankedUser("599.9");

        // when
        LeaderboardRankInfo goldTopARank = leaderboardRankQueryService.getRank(goldTopA).orElseThrow();
        LeaderboardRankInfo goldTopBRank = leaderboardRankQueryService.getRank(goldTopB).orElseThrow();
        LeaderboardRankInfo goldFloorRank = leaderboardRankQueryService.getRank(goldFloor).orElseThrow();
        LeaderboardRankInfo emeraldFloorRank = leaderboardRankQueryService.getRank(emeraldFloor).orElseThrow();
        LeaderboardRankInfo silverTopRank = leaderboardRankQueryService.getRank(silverTop).orElseThrow();

        // then: 전체 순위에서는 위 티어가 앞서지만 같은 랭크대에서는 세지 않는다
        assertThat(goldTopARank.sameTierRank()).isEqualTo(1);
        assertThat(goldTopBRank.sameTierRank()).isEqualTo(1);
        assertThat(goldTopARank.rank()).isEqualTo(goldTopBRank.rank()).isGreaterThan(emeraldFloorRank.rank());
        assertThat(goldFloorRank.sameTierRank()).isGreaterThanOrEqualTo(3);
        assertThat(goldFloorRank.sameTierTotal()).isEqualTo(goldTopARank.sameTierTotal());
        assertThat(silverTopRank.sameTierRank()).isEqualTo(1);
        assertThat(silverTopRank.rank()).isGreaterThan(goldFloorRank.rank());
    }

    // --- 일괄 조회 ---------------------------------------------------------------

    @Test
    @DisplayName("신원 일괄 조회는 ACTIVE 사용자만 홈짐과 함께 돌려준다")
    void shouldReturnActiveSummaries_whenBatchLoaded() {
        // given
        long gymId = insertGym(true);
        long active = insertUser();
        setHomeGym(active, gymId);
        long withdrawn = insertUser();
        withdraw(withdrawn);

        // when
        List<UserSummaryInfo> summaries = userApi.getActiveUserSummaries(List.of(active, withdrawn, active));

        // then
        assertThat(summaries).singleElement().satisfies(summary -> {
            assertThat(summary.userId()).isEqualTo(active);
            assertThat(summary.nickname()).isEqualTo(nicknameOf(active));
            assertThat(summary.profileUrl()).isNotBlank();
            assertThat(summary.homeGymId()).isEqualTo(gymId);
        });
    }

    @Test
    @DisplayName("티어 일괄 조회는 언랭크 사용자를 결과에서 뺀다")
    void shouldOmitUnranked_whenTiersBatchLoaded() {
        // given
        long gold = rankedUser("900.0");
        long unranked = insertUser();
        insertRating(unranked, "900.0", 0);

        // when
        Map<Long, UserTierInfo> tiers = userRatingQueryService.getTiers(List.of(gold, unranked));

        // then
        assertThat(tiers).containsOnlyKeys(gold);
        assertThat(tiers.get(gold).tier()).isEqualTo("GOLD");
        assertThat(tiers.get(gold).division()).isEqualTo(2);
        assertThat(userRatingQueryService.getTier(gold)).isEqualTo(Optional.of(tiers.get(gold)));
    }

    @Test
    @DisplayName("양방향 차단 목록은 내가 차단한 사용자와 나를 차단한 사용자를 모두 담는다")
    void shouldReturnBothDirections_whenBlockedUsersLoaded() {
        // given
        long me = insertUser();
        long blockedByMe = insertUser();
        long blockingMe = insertUser();
        long stranger = insertUser();
        block(me, blockedByMe);
        block(blockingMe, me);

        // when
        Set<Long> blocked = userApi.getBlockedUserIdsEitherDirection(me);

        // then
        assertThat(blocked).containsExactlyInAnyOrder(blockedByMe, blockingMe).doesNotContain(stranger);
    }

    private long rankedUser(String rating) {
        long userId = insertUser();
        insertRating(userId, rating, 10);
        return userId;
    }
}
