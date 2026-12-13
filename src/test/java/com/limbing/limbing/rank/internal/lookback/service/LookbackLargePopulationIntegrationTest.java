package com.limbing.limbing.rank.internal.lookback.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.AopTestUtils;

import com.jayway.jsonpath.JsonPath;
import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * 모집단이 {@code IN} 절 상한을 넘을 때의 경로. 상한을 1로 낮춰 작은 크루로 기간 전체 집계 → Java 거름 경로를 태운다.
 * 범위 밖 사용자의 기록이 전체 집계에는 잡히므로, 그 사용자가 빠지는지로 거름이 동작함을 확인한다.
 */
@DisplayName("톺아보기 대규모 모집단 경로 통합 테스트")
class LookbackLargePopulationIntegrationTest extends RankSeedSupport {

    @Autowired
    private LookbackRankingCalculator lookbackRankingCalculator;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void lowerInClauseLimit() {
        Set<String> keys = redisTemplate.keys("rank:lookback:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
        // @Transactional 프록시의 필드가 아니라 실제 객체의 필드를 바꿔야 계산에 반영된다.
        target().maxInClauseSize = 1;
    }

    @AfterEach
    void restoreInClauseLimit() {
        target().maxInClauseSize = LookbackRankingCalculator.DEFAULT_MAX_IN_CLAUSE_SIZE;
    }

    private LookbackRankingCalculator target() {
        return AopTestUtils.getTargetObject(lookbackRankingCalculator);
    }

    @Test
    @DisplayName("후보가 IN 절 상한을 넘으면 기간 전체를 집계한 뒤 범위 밖 사용자를 걸러 같은 순위를 낸다")
    void shouldFilterInJava_whenCandidatesExceedInClauseLimit() throws Exception {
        // given
        long gym = insertGym(true);
        long v3 = insertMappedDifficulty(gym, "V3", 3, "V3");
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        long leader = insertUser();
        long member = insertUser();
        long outsider = insertUser();
        long crew = insertCrew(leader);
        addCrewMember(crew, member);
        completed(leader, gym, v3, dayThisMonth(1));
        completed(member, gym, v5, dayThisMonth(1));
        completed(outsider, gym, v5, dayThisMonth(1));
        completed(outsider, gym, v5, dayThisMonth(2));

        // when
        String body = mockMvc.perform(get("/api/v1/ranks/lookback")
                        .header("Authorization", bearerToken(leader))
                        .param("scope", "CREW")
                        .param("crewId", String.valueOf(crew)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        // then
        List<Number> userIds = JsonPath.read(body, "$.data.rows[*].userId");
        assertThat(userIds.stream().map(Number::longValue).toList()).containsExactly(member, leader);
        assertThat(((Number) JsonPath.read(body, "$.data.total")).longValue()).isEqualTo(2);
        assertThat(((Number) JsonPath.read(body, "$.data.me.rank")).longValue()).isEqualTo(2);
    }

    @Test
    @DisplayName("조건이 켜지고 범위 모집단이 IN 절 상한을 넘으면 전체 조건 결과와 범위를 Java 에서 교차한다")
    void shouldIntersectInJava_whenFilteredScopeExceedsInClauseLimit() throws Exception {
        // given
        long gym = insertGym(true);
        long v3 = insertMappedDifficulty(gym, "V3", 3, "V3");
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        long leader = insertUser(new Attributes("MALE", 170, 170, 1995, 70));
        long member = insertUser(new Attributes("MALE", 170, 170, 1995, 70));
        long femaleMember = insertUser(new Attributes("FEMALE", 160, 160, 1995, 50));
        long maleOutsider = insertUser(new Attributes("MALE", 170, 170, 1995, 70));
        long crew = insertCrew(leader);
        addCrewMember(crew, member);
        addCrewMember(crew, femaleMember);
        completed(leader, gym, v3, dayThisMonth(1));
        completed(member, gym, v5, dayThisMonth(1));
        completed(femaleMember, gym, v5, dayThisMonth(1));
        completed(maleOutsider, gym, v5, dayThisMonth(1));

        // when
        String body = mockMvc.perform(get("/api/v1/ranks/lookback")
                        .header("Authorization", bearerToken(leader))
                        .param("scope", "CREW")
                        .param("crewId", String.valueOf(crew))
                        .param("gender", "MALE"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        // then
        List<Number> userIds = JsonPath.read(body, "$.data.rows[*].userId");
        assertThat(userIds.stream().map(Number::longValue).toList()).containsExactly(member, leader);
        assertThat(((Number) JsonPath.read(body, "$.data.total")).longValue()).isEqualTo(2);
    }
}
