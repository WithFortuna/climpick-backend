package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("세그먼트 보드 메인 통합 테스트")
class SegmentSummaryIntegrationTest extends SegmentBoardTestSupport {

    @Test
    @DisplayName("메인은 세 보드의 1·2·3위와 내 행을 한 번에 내린다")
    void shouldComposeTopThreeAndMine_whenGymIsMapped() throws Exception {
        // given
        long gym = insertGym(true);
        long v3 = insertMappedDifficulty(gym, "V3", 1, "V3");
        long v5 = insertMappedDifficulty(gym, "V5", 2, "V5");
        long first = insertUser();
        long second = insertUser();
        long third = insertUser();
        long me = insertUser();
        completed(first, gym, v5, dayThisMonth(1));
        completed(first, gym, v5, dayThisMonth(2));
        completed(first, gym, v5, dayThisMonth(3));
        completed(second, gym, v5, dayThisMonth(1));
        completed(second, gym, v5, dayThisMonth(2));
        completed(third, gym, v5, dayThisMonth(1));
        failed(third, gym, v5, dayThisMonth(2));
        completed(me, gym, v3, dayThisMonth(1));

        // when & then
        summary(me, gym, "MONTH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.gym.gymId").value(gym))
                .andExpect(jsonPath("$.data.gym.name").value(gymNameOf(gym)))
                .andExpect(jsonPath("$.data.period").value("MONTH"))
                .andExpect(jsonPath("$.data.kog.available").value(true))
                .andExpect(jsonPath("$.data.kog.top.length()").value(3))
                .andExpect(jsonPath("$.data.kog.top[0].userId").value(first))
                .andExpect(jsonPath("$.data.kog.me.userId").value(me))
                .andExpect(jsonPath("$.data.kog.me.rank").value(4))
                .andExpect(jsonPath("$.data.pacePusher.top.length()").value(3))
                .andExpect(jsonPath("$.data.pacePusher.top[0].userId").value(first))
                .andExpect(jsonPath("$.data.pacePusher.me.rank").value(4))
                .andExpect(jsonPath("$.data.champion.gymDifficulty.gymDifficultyId").value(v3))
                .andExpect(jsonPath("$.data.champion.top.length()").value(1))
                .andExpect(jsonPath("$.data.champion.me.rank").value(1));
    }

    @Test
    @DisplayName("통합 난이도 미매핑 암장이면 KOG 만 비활성이고 나머지 보드는 정상이다")
    void shouldDisableOnlyKog_whenGymIsUnmapped() throws Exception {
        // given
        long gym = insertGym(true);
        long red = insertUnmappedDifficulty(gym, "빨강", 1);
        long me = insertUser();
        completed(me, gym, red, dayThisMonth(1));

        // when & then
        summary(me, gym, "MONTH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kog.available").value(false))
                .andExpect(jsonPath("$.data.kog.top.length()").value(0))
                .andExpect(jsonPath("$.data.kog.me").doesNotExist())
                .andExpect(jsonPath("$.data.pacePusher.me.userId").value(me))
                .andExpect(jsonPath("$.data.champion.gymDifficulty.gymDifficultyId").value(red))
                .andExpect(jsonPath("$.data.champion.me.userId").value(me));
    }

    @Test
    @DisplayName("연간은 올해 1월 1일부터 세고 월간은 이번 달만 센다")
    void shouldApplyUtcPeriodBoundaries_whenPeriodDiffers() throws Exception {
        // given
        long gym = insertGym(true);
        long me = insertUser();
        LocalDate januaryFirst = LocalDate.of(today().getYear(), 1, 1);
        completed(me, gym, null, januaryFirst);
        completed(me, gym, null, dayThisMonth(28));
        completed(me, gym, null, januaryFirst.minusDays(1));
        int expectedMonthVisits = januaryFirst.getMonth() == thisMonth().getMonth() ? 2 : 1;

        // when & then
        summary(me, gym, "YEAR")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.period").value("YEAR"))
                .andExpect(jsonPath("$.data.pacePusher.me.visitDays").value(2));
        summary(me, gym, "MONTH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pacePusher.me.visitDays").value(expectedMonthVisits));
    }

    @Test
    @DisplayName("같은 암장·기간의 두 번째 조회는 캐시된 순위를 그대로 쓴다")
    void shouldServeCachedStandings_whenQueriedAgainWithinTtl() throws Exception {
        // given
        long gym = insertGym(true);
        long v3 = insertMappedDifficulty(gym, "V3", 1, "V3");
        long me = insertUser();
        completed(me, gym, v3, dayThisMonth(1));
        summary(me, gym, "MONTH").andExpect(status().isOk());
        completed(me, gym, v3, dayThisMonth(2));
        completed(insertUser(), gym, v3, dayThisMonth(2));

        // when & then
        summary(me, gym, "MONTH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kog.top.length()").value(1))
                .andExpect(jsonPath("$.data.kog.me.rating.sampleCount").value(1))
                .andExpect(jsonPath("$.data.pacePusher.me.completedCount").value(1))
                .andExpect(jsonPath("$.data.champion.me.completedCount").value(1))
                .andExpect(jsonPath("$.data.champion.top.length()").value(1));
        assertThat(segmentCacheKeys()).hasSize(5)
                .allMatch(key -> key.contains(":" + gym + ":MONTH:" + dayThisMonth(1)));
    }

    @Test
    @DisplayName("다른 사용자가 데운 캐시를 읽어도 차단 마스킹은 보는 사람 기준이다")
    void shouldMaskByCurrentViewer_whenCacheWarmedByAnotherUser() throws Exception {
        // given
        long gym = insertGym(true);
        long v4 = insertMappedDifficulty(gym, "V4", 1, "V4");
        long warmer = insertUser();
        long viewer = insertUser();
        long target = insertUser();
        completed(target, gym, v4, dayThisMonth(1));
        completed(target, gym, v4, dayThisMonth(2));
        block(viewer, target);
        summary(warmer, gym, "MONTH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kog.top[0].userId").value(target))
                .andExpect(jsonPath("$.data.kog.top[0].blocked").value(false))
                .andExpect(jsonPath("$.data.kog.top[0].nickname").value(nicknameOf(target)));

        // when & then
        summary(viewer, gym, "MONTH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kog.top[0].userId").value(target))
                .andExpect(jsonPath("$.data.kog.top[0].blocked").value(true))
                .andExpect(jsonPath("$.data.kog.top[0].nickname").doesNotExist())
                .andExpect(jsonPath("$.data.pacePusher.top[0].blocked").value(true))
                .andExpect(jsonPath("$.data.champion.top[0].blocked").value(true))
                .andExpect(jsonPath("$.data.champion.top[0].profileUrl").doesNotExist());
        assertThat(segmentCacheKeys()).isNotEmpty();
    }
}
