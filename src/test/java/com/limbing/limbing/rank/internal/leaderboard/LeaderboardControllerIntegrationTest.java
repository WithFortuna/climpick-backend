package com.limbing.limbing.rank.internal.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * 리더보드 목록 (RANK-003).
 *
 * <p>테스트 DB 가 공유되므로 전체 랭킹 순서는 다른 테스트가 닿지 않는 높은 점수대(99,000 대)로 시드해 첫 페이지를
 * 시드한 사용자로만 채운다. 같은 랭크대 구간은 포함 여부와 시드끼리의 상대 순위로 단정한다. 첫 페이지는 Redis 에
 * 캐시되므로 매 테스트 전에 리더보드 키를 지운다.
 */
@DisplayName("리더보드 목록 통합 테스트")
class LeaderboardControllerIntegrationTest extends RankSeedSupport {

    private static final String URL = "/api/v1/ranks/leaderboard";

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void clearLeaderboardCache() {
        Set<String> keys = redisTemplate.keys("rank:leaderboard:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    @Test
    @DisplayName("동점은 같은 순위를 받고 다음 순위는 동점 인원만큼 건너뛴다")
    void shouldAssignCompetitionRanks_whenRatingsTie() throws Exception {
        // given
        long first = rankedUser("99100.0");
        long tieA = rankedUser("99090.0");
        long tieB = rankedUser("99090.0");
        long fourth = rankedUser("99080.0");
        long viewer = unrankedUser();

        // when
        String body = leaderboard(viewer, "ALL", null, 4);

        // then
        assertThat(longs(body, "$.data.rows[*].userId")).containsExactly(first, tieA, tieB, fourth);
        assertThat(longs(body, "$.data.rows[*].rank")).containsExactly(1L, 2L, 2L, 4L);
        assertThat(JsonPath.<Double>read(body, "$.data.rows[1].rating.value")).isEqualTo(99090.0);
        assertThat(JsonPath.<String>read(body, "$.data.rows[0].tier.tier")).isEqualTo("MASTER");
        assertThat(JsonPath.<Integer>read(body, "$.data.total")).isGreaterThanOrEqualTo(4);
    }

    @Test
    @DisplayName("페이지가 동점 무리 한가운데서 시작해도 순위는 모집단 전체 기준으로 이어진다")
    void shouldContinueRanksAcrossPages_whenPageStartsInsideTie() throws Exception {
        // given
        long first = rankedUser("99100.0");
        long tieA = rankedUser("99090.0");
        long tieB = rankedUser("99090.0");
        long tieC = rankedUser("99090.0");
        long fifth = rankedUser("99080.0");
        long viewer = unrankedUser();

        // when
        String page1 = leaderboard(viewer, "ALL", null, 2);
        String page2 = leaderboard(viewer, "ALL", JsonPath.read(page1, "$.data.nextCursor"), 2);
        String page3 = leaderboard(viewer, "ALL", JsonPath.read(page2, "$.data.nextCursor"), 2);

        // then
        assertThat(JsonPath.<Boolean>read(page1, "$.data.hasNext")).isTrue();
        assertThat(longs(page1, "$.data.rows[*].userId")).containsExactly(first, tieA);
        assertThat(longs(page1, "$.data.rows[*].rank")).containsExactly(1L, 2L);
        assertThat(longs(page2, "$.data.rows[*].userId")).containsExactly(tieB, tieC);
        assertThat(longs(page2, "$.data.rows[*].rank")).containsExactly(2L, 2L);
        assertThat(JsonPath.<Integer>read(page3, "$.data.rows[0].userId").longValue()).isEqualTo(fifth);
        assertThat(JsonPath.<Integer>read(page3, "$.data.rows[0].rank")).isEqualTo(5);
    }

    @Test
    @DisplayName("같은 랭크대는 내 티어 구간 [하한, 다음 티어 하한) 안의 사용자만 싣는다")
    void shouldListOnlyTierBand_whenSameTierScope() throws Exception {
        // given
        long viewer = rankedUser("200.0");
        long tiedPeer = rankedUser("200.0");
        long topOfSilver = rankedUser("599.9");
        long bronze = rankedUser("199.9");
        long gold = rankedUser("600.0");

        // when
        String silverBody = leaderboard(viewer, "SAME_TIER", null, 50);
        String bronzeBody = leaderboard(bronze, "SAME_TIER", null, 50);

        // then
        List<Long> silverIds = longs(silverBody, "$.data.rows[*].userId");
        assertThat(silverIds).contains(viewer, tiedPeer, topOfSilver).doesNotContain(bronze, gold);
        Map<Long, Long> ranks = ranksById(silverBody);
        assertThat(ranks.get(tiedPeer)).isEqualTo(ranks.get(viewer));
        assertThat(ranks.get(topOfSilver)).isLessThan(ranks.get(viewer));
        assertThat(JsonPath.<Integer>read(silverBody, "$.data.me.sameTierRank").longValue())
                .isEqualTo(ranks.get(viewer));
        assertThat(JsonPath.<String>read(silverBody, "$.data.me.tier.tier")).isEqualTo("SILVER");

        assertThat(longs(bronzeBody, "$.data.rows[*].userId")).contains(bronze).doesNotContain(viewer, tiedPeer);
    }

    @Test
    @DisplayName("언랭크 사용자는 같은 랭크대를 볼 수 없고 전체 랭킹에서는 내 순위가 null 이다")
    void shouldRejectSameTierAndNullMyRank_whenViewerUnranked() throws Exception {
        // given
        long top = rankedUser("99100.0");
        long viewer = unrankedUser();

        // when
        ResultActions sameTier = mockMvc.perform(get(URL).param("scope", "SAME_TIER")
                .header("Authorization", bearerToken(viewer)));
        String body = leaderboard(viewer, "ALL", null, 20);

        // then
        sameTier.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_UNRANKED"));
        assertThat(JsonPath.<Object>read(body, "$.data.me.rank")).isNull();
        assertThat(JsonPath.<Object>read(body, "$.data.me.sameTierRank")).isNull();
        assertThat(JsonPath.<Object>read(body, "$.data.me.tier")).isNull();
        assertThat(JsonPath.<Boolean>read(body, "$.data.me.rating.available")).isFalse();
        assertThat(JsonPath.<Integer>read(body, "$.data.me.userId").longValue()).isEqualTo(viewer);
        assertThat(JsonPath.<Integer>read(body, "$.data.rows[0].userId").longValue()).isEqualTo(top);
    }

    @Test
    @DisplayName("탈퇴한 사용자는 레이팅이 있어도 목록과 순위에서 빠진다")
    void shouldExcludeWithdrawnUser_whenListing() throws Exception {
        // given
        long withdrawn = rankedUser("99200.0");
        withdraw(withdrawn);
        long top = rankedUser("99100.0");
        long viewer = unrankedUser();

        // when
        String body = leaderboard(viewer, "ALL", null, 20);

        // then
        assertThat(longs(body, "$.data.rows[*].userId")).doesNotContain(withdrawn);
        assertThat(JsonPath.<Integer>read(body, "$.data.rows[0].userId").longValue()).isEqualTo(top);
        assertThat(JsonPath.<Integer>read(body, "$.data.rows[0].rank")).isEqualTo(1);
    }

    @Test
    @DisplayName("차단 관계의 행은 양방향 모두 신원과 티어를 가리고 순위와 레이팅은 그대로 둔다")
    void shouldMaskIdentityButKeepRank_whenBlockedEitherDirection() throws Exception {
        // given
        long gymId = insertGym(true);
        long blockedByViewer = rankedUser("99100.0");
        long blockingViewer = rankedUser("99090.0");
        setHomeGym(blockedByViewer, gymId);
        long viewer = rankedUser("99080.0");
        long bystander = unrankedUser();
        block(viewer, blockedByViewer);
        block(blockingViewer, viewer);

        // when
        String viewerBody = leaderboard(viewer, "ALL", null, 3);
        String bystanderBody = leaderboard(bystander, "ALL", null, 3);

        // then
        assertThat(longs(viewerBody, "$.data.rows[*].userId")).containsExactly(blockedByViewer, blockingViewer, viewer);
        assertThat(longs(viewerBody, "$.data.rows[*].rank")).containsExactly(1L, 2L, 3L);
        assertThat(JsonPath.<List<Boolean>>read(viewerBody, "$.data.rows[*].blocked")).containsExactly(true, true, false);
        for (int index = 0; index < 2; index++) {
            String row = "$.data.rows[" + index + "]";
            assertThat(JsonPath.<Object>read(viewerBody, row + ".nickname")).isNull();
            assertThat(JsonPath.<Object>read(viewerBody, row + ".profileUrl")).isNull();
            assertThat(JsonPath.<Object>read(viewerBody, row + ".homeGymName")).isNull();
            assertThat(JsonPath.<Object>read(viewerBody, row + ".tier")).isNull();
            assertThat(JsonPath.<Object>read(viewerBody, row + ".rating.value")).isNotNull();
        }
        assertThat(JsonPath.<String>read(viewerBody, "$.data.rows[2].nickname")).isEqualTo(nicknameOf(viewer));

        assertThat(JsonPath.<List<Boolean>>read(bystanderBody, "$.data.rows[*].blocked")).containsOnly(false);
        assertThat(JsonPath.<String>read(bystanderBody, "$.data.rows[0].nickname")).isEqualTo(nicknameOf(blockedByViewer));
        assertThat(JsonPath.<String>read(bystanderBody, "$.data.rows[0].homeGymName")).isEqualTo(gymNameOf(gymId));
        assertThat(JsonPath.<String>read(bystanderBody, "$.data.rows[0].tier.tier")).isEqualTo("MASTER");
    }

    @Test
    @DisplayName("행과 내 카드의 홈짐은 지정 홈짐(비활성 암장이어도) → 완등 최다 암장 → null 순으로 고른다")
    void shouldResolveHomeGymLikeProfile_whenRowsAndMeCardBuilt() throws Exception {
        // given
        long gymA = insertGym(true);
        long gymB = insertGym(true);
        long closedGym = insertGym(false);
        long designated = rankedUser("99100.0");
        setHomeGym(designated, gymA);
        completed(designated, gymB, null, LocalDate.now().minusDays(1));
        completed(designated, gymB, null, LocalDate.now().minusDays(1));
        long viewer = rankedUser("99090.0");
        completed(viewer, gymB, null, LocalDate.now().minusDays(1));
        completed(viewer, gymB, null, LocalDate.now().minusDays(1));
        completed(viewer, gymA, null, LocalDate.now().minusDays(1));
        long closedDesignated = rankedUser("99080.0");
        setHomeGym(closedDesignated, closedGym);
        completed(closedDesignated, gymA, null, LocalDate.now().minusDays(1));
        long noHomeGym = rankedUser("99070.0");

        // when
        String body = leaderboard(viewer, "ALL", null, 4);

        // then - 지정이 기록보다 우선(비활성 암장이어도), 미지정은 완등 최다 암장, 둘 다 없으면 null
        assertThat(longs(body, "$.data.rows[*].userId"))
                .containsExactly(designated, viewer, closedDesignated, noHomeGym);
        assertThat(JsonPath.<String>read(body, "$.data.rows[0].homeGymName")).isEqualTo(gymNameOf(gymA));
        assertThat(JsonPath.<String>read(body, "$.data.rows[1].homeGymName")).isEqualTo(gymNameOf(gymB));
        assertThat(JsonPath.<String>read(body, "$.data.rows[2].homeGymName")).isEqualTo(gymNameOf(closedGym));
        assertThat(JsonPath.<Object>read(body, "$.data.rows[3].homeGymName")).isNull();
        assertThat(JsonPath.<Integer>read(body, "$.data.me.homeGym.gymId").longValue()).isEqualTo(gymB);
        assertThat(JsonPath.<String>read(body, "$.data.me.homeGym.name")).isEqualTo(gymNameOf(gymB));
        assertThat(JsonPath.<Integer>read(body, "$.data.me.rank")).isEqualTo(2);
    }

    @Test
    @DisplayName("첫 페이지는 보는 사람과 무관하게 캐시되고 내 카드는 매번 새로 계산한다")
    void shouldServeCachedFirstPageButFreshMe_whenRatingChangesAfterFirstRequest() throws Exception {
        // given
        long top = rankedUser("99100.0");
        long second = rankedUser("99090.0");
        long firstViewer = unrankedUser();
        long secondViewer = unrankedUser();
        leaderboard(firstViewer, "ALL", null, 2);
        jdbcTemplate.update("UPDATE rank_user_ratings SET rating_score = 99200.0 WHERE user_id = ?", second);

        // when
        String cached = leaderboard(secondViewer, "ALL", null, 2);
        String meOfUpdated = leaderboard(second, "ALL", null, 2);
        clearLeaderboardCache();
        String recomputed = leaderboard(secondViewer, "ALL", null, 2);

        // then
        assertThat(redisTemplate.hasKey("rank:leaderboard:ALL:-:2")).isTrue();
        assertThat(longs(cached, "$.data.rows[*].userId")).containsExactly(top, second);
        assertThat(JsonPath.<Double>read(cached, "$.data.rows[1].rating.value")).isEqualTo(99090.0);
        assertThat(JsonPath.<Integer>read(meOfUpdated, "$.data.me.rank")).isEqualTo(1);
        assertThat(JsonPath.<Double>read(meOfUpdated, "$.data.me.rating.value")).isEqualTo(99200.0);
        assertThat(longs(recomputed, "$.data.rows[*].userId")).containsExactly(second, top);
    }

    @Test
    @DisplayName("알 수 없는 탭 값은 다른 랭크 보드와 같은 RANK_INVALID_FILTER 400 이다")
    void shouldReturnBadRequest_whenScopeUnknown() throws Exception {
        // given
        long viewer = unrankedUser();

        // when
        ResultActions result = mockMvc.perform(get(URL).param("scope", "WEEKLY")
                .header("Authorization", bearerToken(viewer)));

        // then
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
    }

    private long rankedUser(String rating) {
        long userId = insertUser();
        insertRating(userId, rating, 10);
        return userId;
    }

    private long unrankedUser() {
        long userId = insertUser();
        insertUnratedStat(userId);
        return userId;
    }

    private String leaderboard(long viewerId, String scope, String cursor, int size) throws Exception {
        var request = get(URL)
                .param("scope", scope)
                .param("size", String.valueOf(size))
                .header("Authorization", bearerToken(viewerId));
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static List<Long> longs(String body, String path) {
        List<Number> values = JsonPath.read(body, path);
        return values.stream().map(Number::longValue).toList();
    }

    private static Map<Long, Long> ranksById(String body) {
        List<Long> ids = longs(body, "$.data.rows[*].userId");
        List<Long> ranks = longs(body, "$.data.rows[*].rank");
        Map<Long, Long> result = new HashMap<>();
        for (int index = 0; index < ids.size(); index++) {
            result.put(ids.get(index), ranks.get(index));
        }
        return result;
    }
}
