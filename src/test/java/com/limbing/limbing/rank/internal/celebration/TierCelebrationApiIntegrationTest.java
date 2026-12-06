package com.limbing.limbing.rank.internal.celebration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * 티어 승급 연출 조회·확인 API (RANK-009).
 *
 * <p>스냅샷 행은 {@code RankSeedSupport} 가 지우지 않으므로 여기서 직접 지운다(FK 가 없어 순서는 무관하다).
 */
@DisplayName("티어 승급 연출 API 통합 테스트")
class TierCelebrationApiIntegrationTest extends RankSeedSupport {

    private static final String QUERY = "/api/v1/users/me/tier-celebration";
    private static final String SEEN = "/api/v1/users/me/tier-celebration/seen";

    private final List<Long> seeded = new ArrayList<>();

    @AfterEach
    void clearSnapshots() {
        seeded.forEach(id -> jdbcTemplate.update("DELETE FROM rank_achievement_snapshots WHERE user_id = ?", id));
    }

    @Test
    @DisplayName("언랭크면 pending 이 false 이고 티어·디비전·축하한 티어가 모두 null 이다")
    void shouldReturnNotPendingWithNulls_whenUnranked() throws Exception {
        // given
        long me = user();
        insertUnratedStat(me);

        // when / then
        mockMvc.perform(get(QUERY).header("Authorization", bearerToken(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(false))
                .andExpect(jsonPath("$.data.tier").value((Object) null))
                .andExpect(jsonPath("$.data.division").value((Object) null))
                .andExpect(jsonPath("$.data.celebratedTier").value((Object) null));
    }

    @Test
    @DisplayName("브론즈는 축하한 티어가 없어도 pending 이 아니다")
    void shouldReturnNotPending_whenBronze() throws Exception {
        // given
        long me = user();
        insertRating(me, "10.0", 3);

        // when / then
        mockMvc.perform(get(QUERY).header("Authorization", bearerToken(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(false))
                .andExpect(jsonPath("$.data.tier").value("BRONZE"))
                .andExpect(jsonPath("$.data.division").value(3));
    }

    @Test
    @DisplayName("축하한 티어가 없는 실버 이상은 pending 이고, 마스터는 디비전이 null 이다")
    void shouldReturnPending_whenAboveBronzeAndNeverCelebrated() throws Exception {
        // given
        long silver = user();
        insertRating(silver, "250.0", 3);
        long master = user();
        insertRating(master, "12000.0", 3);

        // when / then
        mockMvc.perform(get(QUERY).header("Authorization", bearerToken(silver)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(true))
                .andExpect(jsonPath("$.data.tier").value("SILVER"))
                .andExpect(jsonPath("$.data.division").value(3))
                .andExpect(jsonPath("$.data.celebratedTier").value((Object) null));
        mockMvc.perform(get(QUERY).header("Authorization", bearerToken(master)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(true))
                .andExpect(jsonPath("$.data.tier").value("MASTER"))
                .andExpect(jsonPath("$.data.division").value((Object) null));
    }

    @Test
    @DisplayName("seen 을 보내면 pending 이 꺼지고, 다시 보내도 같다")
    void shouldClearPendingIdempotently_whenSeen() throws Exception {
        // given
        long me = user();
        insertRating(me, "700.0", 3);

        // when
        markSeen(me, "GOLD").andExpect(status().isOk());
        markSeen(me, "GOLD").andExpect(status().isOk());

        // then
        mockMvc.perform(get(QUERY).header("Authorization", bearerToken(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(false))
                .andExpect(jsonPath("$.data.tier").value("GOLD"))
                .andExpect(jsonPath("$.data.division").value(3))
                .andExpect(jsonPath("$.data.celebratedTier").value("GOLD"));
        assertThat(celebratedTierOf(me)).isEqualTo("GOLD");
    }

    @Test
    @DisplayName("seen 의 티어가 저장값보다 낮거나 같으면 무시하고 200 이다")
    void shouldIgnoreSeen_whenTierNotHigherThanCelebrated() throws Exception {
        // given
        long me = user();
        insertRating(me, "700.0", 3);
        markSeen(me, "GOLD").andExpect(status().isOk());

        // when
        markSeen(me, "SILVER").andExpect(status().isOk());

        // then
        assertThat(celebratedTierOf(me)).isEqualTo("GOLD");
    }

    @Test
    @DisplayName("조회와 재생 사이에 또 올랐으면 seen 의 낮은 티어가 위 티어의 연출을 덮지 않는다")
    void shouldKeepPending_whenPromotedAgainBeforeSeen() throws Exception {
        // given
        long me = user();
        insertRating(me, "1600.0", 3);

        // when
        markSeen(me, "GOLD").andExpect(status().isOk());

        // then
        mockMvc.perform(get(QUERY).header("Authorization", bearerToken(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(true))
                .andExpect(jsonPath("$.data.tier").value("EMERALD"))
                .andExpect(jsonPath("$.data.celebratedTier").value("GOLD"));
    }

    @Test
    @DisplayName("seen 의 tier 가 없거나 알 수 없는 값이면 400 이다")
    void shouldReject_whenSeenTierMissingOrUnknown() throws Exception {
        // given
        long me = user();
        insertRating(me, "700.0", 3);

        // when / then
        mockMvc.perform(post(SEEN).header("Authorization", bearerToken(me))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(SEEN).header("Authorization", bearerToken(me))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tier\": \"PLATINUM\"}"))
                .andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rank_achievement_snapshots WHERE user_id = ?", Long.class, me)).isZero();
    }

    @Test
    @DisplayName("seen 의 티어가 현재 티어보다 높으면 현재 티어로 잘라 저장한다")
    void shouldCapSeenAtCurrentTier_whenSeenTierAboveCurrent() throws Exception {
        // given
        long me = user();
        insertRating(me, "700.0", 3);

        // when
        markSeen(me, "MASTER").andExpect(status().isOk());

        // then
        assertThat(celebratedTierOf(me)).isEqualTo("GOLD");
    }

    @Test
    @DisplayName("언랭크 사용자의 seen 은 무시한다")
    void shouldIgnoreSeen_whenUnranked() throws Exception {
        // given
        long me = user();
        insertUnratedStat(me);

        // when
        markSeen(me, "GOLD").andExpect(status().isOk());

        // then
        assertThat(celebratedTierOf(me)).isNull();
    }

    @Test
    @DisplayName("인증 없이는 401 이다")
    void shouldReturn401_whenUnauthenticated() throws Exception {
        // given
        String body = "{\"tier\": \"GOLD\"}";

        // when / then
        mockMvc.perform(get(QUERY)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(SEEN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
    }

    private long user() {
        long id = insertUser();
        seeded.add(id);
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions markSeen(long userId, String tier) throws Exception {
        return mockMvc.perform(post(SEEN).header("Authorization", bearerToken(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tier\": \"" + tier + "\"}"));
    }

    private String celebratedTierOf(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT celebrated_tier FROM rank_achievement_snapshots WHERE user_id = ?", String.class, userId);
    }
}
