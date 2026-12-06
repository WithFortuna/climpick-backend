package com.limbing.limbing.rank.internal.personalbest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * Personal Best (RANK-006).
 *
 * <p>기간 경계는 주인 timezone(시드 사용자는 Asia/Seoul)이다. 기록은 서울 기준 지난달 중순에 심어 UTC 와 서울의 날짜
 * 차이나 월 경계에 흔들리지 않게 한다.
 */
@DisplayName("Personal Best 통합 테스트")
class PersonalBestIntegrationTest extends RankSeedSupport {

    private static final String URL = "/api/v1/users/me/personal-best";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private long me;
    private long gym;
    private long v3;
    private long v5;
    private YearMonth lastMonth;

    @BeforeEach
    void setUp() {
        me = insertUser();
        gym = insertGym(true);
        v3 = insertMappedDifficulty(gym, "V3", 3, "V3");
        v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        lastMonth = YearMonth.now(SEOUL).minusMonths(1);
    }

    @Test
    @DisplayName("그 암장·기간의 내 영상 완등만 최신순으로 싣고 칩·최고 기록·영상 수를 함께 준다")
    void shouldListOnlyVideoCompletions_whenOtherRecordsExist() throws Exception {
        // given
        long newerV5 = completed(me, gym, v5, day(20));
        jdbcTemplate.update("UPDATE records SET content = ? WHERE video_id = ?", "드디어 완등", newerV5);
        long olderV3 = completed(me, gym, v3, day(10));
        completedWithoutVideo(me, gym, v5, day(11));
        failed(me, gym, v5, day(12));
        softDelete(completed(me, gym, v5, day(13)));
        insertRecord(me, gym, v5, day(14), "SUCCESS", "PROCESSING", null);
        completed(me, insertGym(true), null, day(15));
        completed(me, gym, v5, lastMonth.minusMonths(1).atDay(15));
        completed(insertUser(), gym, v5, day(16));

        // when
        String body = personalBest(lastMonthParams());

        // then
        assertThat(longs(body, "$.data.rows[*].recordId")).containsExactly(newerV5, olderV3);
        assertThat(JsonPath.<Integer>read(body, "$.data.videoCount")).isEqualTo(2);
        assertThat(JsonPath.<String>read(body, "$.data.gym.name")).isEqualTo(gymNameOf(gym));
        assertThat(JsonPath.<String>read(body, "$.data.period.type")).isEqualTo("MONTH");
        assertThat(JsonPath.<Integer>read(body, "$.data.period.year")).isEqualTo(lastMonth.getYear());
        assertThat(JsonPath.<Integer>read(body, "$.data.period.month")).isEqualTo(lastMonth.getMonthValue());
        assertThat(longs(body, "$.data.difficulties[*].gymDifficultyId")).containsExactly(v3, v5);
        assertThat(longs(body, "$.data.difficulties[*].completedCount")).containsExactly(1L, 1L);
        assertThat(JsonPath.<Integer>read(body, "$.data.best.difficulty.gymDifficultyId").longValue())
                .isEqualTo(v5);
        assertThat(JsonPath.<Integer>read(body, "$.data.best.completedCount")).isEqualTo(1);

        String newest = "$.data.rows[0]";
        String videoUrl = JsonPath.read(body, newest + ".videoUrl");
        assertThat(videoUrl).isNotBlank();
        assertThat(JsonPath.<String>read(body, newest + ".thumbnailUrl")).isEqualTo(videoUrl + "-thumb");
        assertThat(JsonPath.<String>read(body, newest + ".standardDifficulty.name")).isEqualTo("V5");
        assertThat(JsonPath.<Integer>read(body, newest + ".standardDifficulty.standardDifficultyId").longValue())
                .isEqualTo(standardDifficultyId("V5"));
        assertThat(JsonPath.<String>read(body, newest + ".holdColor.hexCode")).isEqualTo("#FF0000");
        assertThat(JsonPath.<String>read(body, newest + ".gymDifficulty.name")).isEqualTo("V5");
        assertThat(JsonPath.<Integer>read(body, newest + ".gymDifficulty.sortOrder")).isEqualTo(5);
        assertThat(JsonPath.<String>read(body, newest + ".climbDate")).isEqualTo(day(20).toString());
        assertThat(JsonPath.<String>read(body, newest + ".content")).isEqualTo("드디어 완등");
        assertThat(JsonPath.<Boolean>read(body, "$.data.hasNext")).isFalse();
    }

    @Test
    @DisplayName("난이도 칩을 고르면 그리드·영상 수·최고 기록은 그 난이도만 보고 칩 목록은 그대로다")
    void shouldFilterRowsButKeepChips_whenDifficultySelected() throws Exception {
        // given
        completed(me, gym, v5, day(20));
        long firstV3 = completed(me, gym, v3, day(10));
        long secondV3 = completed(me, gym, v3, day(11));
        long noDifficulty = completed(me, gym, null, day(12));

        // when
        String all = personalBest(lastMonthParams());
        String onlyV3 = personalBest(lastMonthParams().param("gymDifficultyId", String.valueOf(v3)));

        // then - 난이도 미입력 기록은 칩이 없어 전체에만 나온다
        assertThat(longs(all, "$.data.rows[*].recordId")).contains(noDifficulty).hasSize(4);
        assertThat(JsonPath.<Object>read(all, "$.data.rows[1].gymDifficulty")).isNull();
        assertThat(longs(onlyV3, "$.data.rows[*].recordId")).containsExactly(secondV3, firstV3);
        assertThat(JsonPath.<Integer>read(onlyV3, "$.data.videoCount")).isEqualTo(2);
        assertThat(longs(onlyV3, "$.data.difficulties[*].gymDifficultyId")).containsExactly(v3, v5);
        assertThat(JsonPath.<Integer>read(onlyV3, "$.data.best.difficulty.gymDifficultyId").longValue())
                .isEqualTo(v3);
        assertThat(JsonPath.<Integer>read(onlyV3, "$.data.best.completedCount")).isEqualTo(2);
    }

    @Test
    @DisplayName("통합 난이도에 매핑되지 않은 암장은 암장의 정렬 순서로 최고 기록을 고른다")
    void shouldPickBestBySortOrder_whenGymUnmapped() throws Exception {
        // given
        long unmappedGym = insertGym(true);
        long easy = insertUnmappedDifficulty(unmappedGym, "초록", 1);
        long hard = insertUnmappedDifficulty(unmappedGym, "빨강", 2);
        completed(me, unmappedGym, easy, day(10));
        completed(me, unmappedGym, easy, day(11));
        completed(me, unmappedGym, hard, day(5));

        // when
        String body = personalBest(lastMonthParams(unmappedGym));

        // then
        assertThat(JsonPath.<Integer>read(body, "$.data.best.difficulty.gymDifficultyId").longValue())
                .isEqualTo(hard);
        assertThat(JsonPath.<Integer>read(body, "$.data.best.completedCount")).isEqualTo(1);
        assertThat(JsonPath.<Object>read(body, "$.data.rows[0].standardDifficulty")).isNull();
    }

    @Test
    @DisplayName("통합 난이도 점수가 같으면 최근에 등반한 난이도를 최고 기록으로 고른다")
    void shouldBreakTieByLatestClimbDate_whenStandardScoresEqual() throws Exception {
        // given
        long otherV5 = insertMappedDifficulty(gym, "V5-b", 6, "V5");
        completed(me, gym, v5, day(20));
        completed(me, gym, otherV5, day(10));

        // when
        String body = personalBest(lastMonthParams());

        // then
        assertThat(JsonPath.<Integer>read(body, "$.data.best.difficulty.gymDifficultyId").longValue())
                .isEqualTo(v5);
    }

    @Test
    @DisplayName("그리드는 한 번에 30건씩 커서를 따라 중복 없이 이어진다")
    void shouldPageThirtyAtATime_whenMoreRecordsExist() throws Exception {
        // given
        List<Long> seeded = new ArrayList<>();
        for (int index = 0; index < 31; index++) {
            seeded.add(completed(me, gym, v3, day(1 + index % 25)));
        }

        // when
        String page1 = personalBest(lastMonthParams());
        String page2 = personalBest(lastMonthParams().param("cursor", JsonPath.<String>read(page1, "$.data.nextCursor")));

        // then
        assertThat(longs(page1, "$.data.rows[*].recordId")).hasSize(30);
        assertThat(JsonPath.<Boolean>read(page1, "$.data.hasNext")).isTrue();
        assertThat(longs(page2, "$.data.rows[*].recordId")).hasSize(1);
        assertThat(JsonPath.<Boolean>read(page2, "$.data.hasNext")).isFalse();
        assertThat(JsonPath.<Object>read(page2, "$.data.nextCursor")).isNull();
        List<Long> all = new ArrayList<>(longs(page1, "$.data.rows[*].recordId"));
        all.addAll(longs(page2, "$.data.rows[*].recordId"));
        assertThat(all).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(seeded);
        assertThat(JsonPath.<Integer>read(page2, "$.data.videoCount")).isEqualTo(31);
    }

    @Test
    @DisplayName("연·월을 생략하면 내 timezone 의 이번 달이고 연간이면 올해 전체다")
    void shouldDefaultToCurrentPeriod_whenYearAndMonthOmitted() throws Exception {
        // given
        LocalDate today = LocalDate.now(SEOUL);
        long thisMonth = completed(me, gym, v3, today);
        long earlierThisYear = completed(me, gym, v3, LocalDate.of(today.getYear(), 1, 1));

        // when
        String monthly = personalBest(get(URL).param("gymId", String.valueOf(gym)));
        String yearly = personalBest(get(URL).param("gymId", String.valueOf(gym)).param("period", "YEAR"));

        // then
        assertThat(JsonPath.<Integer>read(monthly, "$.data.period.month")).isEqualTo(today.getMonthValue());
        assertThat(longs(monthly, "$.data.rows[*].recordId")).contains(thisMonth);
        assertThat(JsonPath.<String>read(yearly, "$.data.period.type")).isEqualTo("YEAR");
        assertThat(JsonPath.<Object>read(yearly, "$.data.period.month")).isNull();
        assertThat(longs(yearly, "$.data.rows[*].recordId")).contains(thisMonth, earlierThisYear);
    }

    @Test
    @DisplayName("암장을 고르지 않으면 활성 암장 전체의 기록을 통합 난이도 칩으로 묶는다")
    void shouldGroupByStandardDifficulty_whenGymOmitted() throws Exception {
        // given - 다른 암장의 V5 와 검수 대기 난이도(V3 매핑)도 같은 통합 난이도 칩에 들어간다
        long otherGym = insertGym(true);
        long otherV5 = insertMappedDifficulty(otherGym, "빨강", 4, "V5");
        long pendingV3 = insertDifficulty(otherGym, "노랑", 2, PENDING_REVIEW, standardDifficultyId("V3"));
        long unmapped = insertUnmappedDifficulty(otherGym, "검정", 9);
        long inactiveGym = insertGym(false);
        long inactiveV5 = insertMappedDifficulty(inactiveGym, "V5", 5, "V5");
        long myV5 = completed(me, gym, v5, day(20));
        long otherGymV5 = completed(me, otherGym, otherV5, day(18));
        long myV3 = completed(me, gym, v3, day(16));
        long pending = completed(me, otherGym, pendingV3, day(14));
        long unmappedRecord = completed(me, otherGym, unmapped, day(12));
        long noDifficulty = completed(me, otherGym, null, day(10));
        completed(me, inactiveGym, inactiveV5, day(19));

        // when
        String body = personalBest(lastMonthParams(null));

        // then
        assertThat(JsonPath.<Object>read(body, "$.data.gym")).isNull();
        assertThat(longs(body, "$.data.rows[*].recordId"))
                .containsExactly(myV5, otherGymV5, myV3, pending, unmappedRecord, noDifficulty);
        assertThat(longs(body, "$.data.rows[*].gym.gymId"))
                .containsExactly(gym, otherGym, gym, otherGym, otherGym, otherGym);
        assertThat(JsonPath.<String>read(body, "$.data.rows[1].gym.name")).isEqualTo(gymNameOf(otherGym));
        assertThat(JsonPath.<Integer>read(body, "$.data.videoCount")).isEqualTo(6);
        assertThat(longs(body, "$.data.difficulties[*].standardDifficultyId"))
                .containsExactly(standardDifficultyId("V3"), standardDifficultyId("V5"));
        assertThat(JsonPath.<List<String>>read(body, "$.data.difficulties[*].type")).containsOnly("STANDARD");
        assertThat(JsonPath.<List<String>>read(body, "$.data.difficulties[*].name")).containsExactly("V3", "V5");
        assertThat(JsonPath.<List<Object>>read(body, "$.data.difficulties[*].gymDifficultyId")).containsOnlyNulls();
        assertThat(longs(body, "$.data.difficulties[*].sortOrder"))
                .containsExactly((long) scoreValueOf("V3"), (long) scoreValueOf("V5"));
        assertThat(longs(body, "$.data.difficulties[*].completedCount")).containsExactly(2L, 2L);
        assertThat(JsonPath.<Integer>read(body, "$.data.best.difficulty.standardDifficultyId").longValue())
                .isEqualTo(standardDifficultyId("V5"));
        assertThat(JsonPath.<Integer>read(body, "$.data.best.completedCount")).isEqualTo(2);
        assertThat(JsonPath.<String>read(body, "$.data.rows[1].gymDifficulty.name")).isEqualTo("빨강");
    }

    @Test
    @DisplayName("전체 암장에서 통합 난이도 칩을 고르면 여러 암장의 그 난이도 기록만 보고 칩 목록은 그대로다")
    void shouldFilterByStandardDifficulty_whenStandardChipSelected() throws Exception {
        // given
        long otherGym = insertGym(true);
        long otherV3 = insertMappedDifficulty(otherGym, "주황", 1, "V3");
        completed(me, gym, v5, day(20));
        long myV3 = completed(me, gym, v3, day(15));
        long otherGymV3 = completed(me, otherGym, otherV3, day(18));

        // when
        String body = personalBest(lastMonthParams(null)
                .param("standardDifficultyId", String.valueOf(standardDifficultyId("V3"))));

        // then
        assertThat(longs(body, "$.data.rows[*].recordId")).containsExactly(otherGymV3, myV3);
        assertThat(JsonPath.<Integer>read(body, "$.data.videoCount")).isEqualTo(2);
        assertThat(longs(body, "$.data.difficulties[*].standardDifficultyId"))
                .containsExactly(standardDifficultyId("V3"), standardDifficultyId("V5"));
        assertThat(JsonPath.<Integer>read(body, "$.data.best.difficulty.standardDifficultyId").longValue())
                .isEqualTo(standardDifficultyId("V3"));
        assertThat(JsonPath.<Integer>read(body, "$.data.best.completedCount")).isEqualTo(2);
    }

    @Test
    @DisplayName("비활성 암장은 404, 미래 달·다른 암장 난이도·모드에 맞지 않는 칩·없는 통합 난이도는 400 이다")
    void shouldReject_whenRequestInvalid() throws Exception {
        // given
        long inactiveGym = insertGym(false);
        long otherGymDifficulty = insertMappedDifficulty(insertGym(true), "V3", 3, "V3");
        YearMonth nextMonth = YearMonth.now(SEOUL).plusMonths(1);

        // when & then
        mockMvc.perform(authorized(get(URL).param("gymId", String.valueOf(inactiveGym))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RANK_GYM_NOT_FOUND"));
        mockMvc.perform(authorized(get(URL).param("gymId", String.valueOf(gym))
                        .param("year", String.valueOf(nextMonth.getYear()))
                        .param("month", String.valueOf(nextMonth.getMonthValue()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_FUTURE_PERIOD"));
        mockMvc.perform(authorized(lastMonthParams().param("gymDifficultyId", String.valueOf(otherGymDifficulty))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
        mockMvc.perform(authorized(lastMonthParams(null).param("gymDifficultyId", String.valueOf(v3))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
        mockMvc.perform(authorized(lastMonthParams()
                        .param("standardDifficultyId", String.valueOf(standardDifficultyId("V3")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
        mockMvc.perform(authorized(lastMonthParams(null).param("standardDifficultyId", "999999")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
    }

    private LocalDate day(int dayOfMonth) {
        return lastMonth.atDay(dayOfMonth);
    }

    private MockHttpServletRequestBuilder lastMonthParams() {
        return lastMonthParams(gym);
    }

    /** {@code gymId} 가 null 이면 전체 암장이다. */
    private MockHttpServletRequestBuilder lastMonthParams(Long gymId) {
        MockHttpServletRequestBuilder request = gymId == null
                ? get(URL)
                : get(URL).param("gymId", String.valueOf(gymId));
        return request
                .param("period", "MONTH")
                .param("year", String.valueOf(lastMonth.getYear()))
                .param("month", String.valueOf(lastMonth.getMonthValue()));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) throws Exception {
        return request.header("Authorization", bearerToken(me));
    }

    private String personalBest(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(authorized(request))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static List<Long> longs(String body, String path) {
        List<Number> values = JsonPath.read(body, path);
        return values.stream().map(Number::longValue).toList();
    }
}
