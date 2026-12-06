package com.limbing.limbing.rank.internal.gymvisit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * 지도 — 암장별 방문 빈도 (RANK-007).
 *
 * <p>기간 경계는 주인 timezone(시드 사용자는 Asia/Seoul)이다. 기록은 서울 기준 지난달 중순에 심는다.
 */
@DisplayName("지도(암장별 방문 빈도) 통합 테스트")
class GymVisitIntegrationTest extends RankSeedSupport {

    private static final String URL = "/api/v1/users/me/gym-visits";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private long me;
    private YearMonth lastMonth;

    @BeforeEach
    void setUp() {
        me = insertUser();
        lastMonth = YearMonth.now(SEOUL).minusMonths(1);
    }

    @Test
    @DisplayName("방문은 (등반일, 암장) 고유 조합이고 영상 없는 기록·실패 기록도 세며 비활성 암장은 뺀다")
    void shouldCountVisitsPerClimbDay_whenRecordsSpanGymsAndDays() throws Exception {
        // given
        long gymA = locatedGym("37.497900", "127.027600");
        long gymB = locatedGym("37.566500", "126.978000");
        long gymWithoutCoordinates = insertGym(true);
        long inactiveGym = insertGym(false);
        completed(me, gymA, null, day(10));
        completedWithoutVideo(me, gymA, null, day(10));
        failed(me, gymB, null, day(10));
        failedWithoutVideo(me, gymA, null, day(12));
        completed(me, gymWithoutCoordinates, null, day(12));
        completed(me, inactiveGym, null, day(12));
        softDelete(completed(me, gymB, null, day(14)));
        completed(me, gymB, null, lastMonth.minusMonths(1).atDay(15));
        completed(insertUser(), gymB, null, day(14));

        // when
        String body = gymVisits(lastMonthParams());

        // then - A 는 10일·12일 2회, 같은 날 두 기록은 1회다. 동률(1회)은 완등 수가 많은 쪽이 앞이다
        assertThat(longs(body, "$.data.gyms[*].gymId")).containsExactly(gymA, gymWithoutCoordinates, gymB);
        assertThat(longs(body, "$.data.gyms[*].visitCount")).containsExactly(2L, 1L, 1L);
        assertThat(longs(body, "$.data.gyms[*].completedCount")).containsExactly(2L, 1L, 0L);
        assertThat(JsonPath.<Integer>read(body, "$.data.totalGyms")).isEqualTo(3);
        assertThat(JsonPath.<String>read(body, "$.data.gyms[0].name")).isEqualTo(gymNameOf(gymA));
        assertThat(JsonPath.<String>read(body, "$.data.gyms[0].region")).isEqualTo("서울 강남구");
        assertThat(JsonPath.<Double>read(body, "$.data.gyms[0].latitude")).isEqualTo(37.4979);
        assertThat(JsonPath.<Double>read(body, "$.data.gyms[0].longitude")).isEqualTo(127.0276);
        assertThat(JsonPath.<Object>read(body, "$.data.gyms[1].latitude")).isNull();
        assertThat(JsonPath.<Object>read(body, "$.data.gyms[1].longitude")).isNull();
        assertThat(JsonPath.<String>read(body, "$.data.period.type")).isEqualTo("MONTH");
        assertThat(JsonPath.<Integer>read(body, "$.data.period.month")).isEqualTo(lastMonth.getMonthValue());
    }

    @Test
    @DisplayName("같은 달 통계 탭의 방문한 암장과 방문 횟수·완등 수가 같다")
    void shouldMatchMonthlyStatistics_whenSameMonthQueried() throws Exception {
        // given
        long gymA = locatedGym("37.497900", "127.027600");
        long gymB = insertGym(true);
        completed(me, gymA, null, day(3));
        completedWithoutVideo(me, gymA, null, day(3));
        failed(me, gymA, null, day(9));
        failedWithoutVideo(me, gymB, null, day(9));
        completed(me, gymB, null, day(20));

        // when
        String visits = gymVisits(lastMonthParams());
        String statistics = mockMvc.perform(get("/api/v1/users/me/statistics/monthly")
                        .param("month", lastMonth.toString())
                        .header("Authorization", bearerToken(me)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // then
        for (long gymId : List.of(gymA, gymB)) {
            Map<String, Object> visit = single(visits, "$.data.gyms[?(@.gymId == " + gymId + ")]");
            Map<String, Object> statistic = single(statistics, "$.data.visitedGyms.gyms[?(@.gymId == " + gymId + ")]");
            assertThat(((Number) visit.get("visitCount")).intValue())
                    .isEqualTo(((Number) statistic.get("visitCount")).intValue());
            assertThat(((Number) visit.get("completedCount")).intValue())
                    .isEqualTo(((Number) statistic.get("completedProblemCount")).intValue());
        }
    }

    @Test
    @DisplayName("연·월을 생략하면 내 timezone 의 이번 달이고 기록이 없으면 빈 목록이다")
    void shouldReturnEmptyCurrentMonth_whenNoRecord() throws Exception {
        // given
        LocalDate today = LocalDate.now(SEOUL);

        // when
        String body = gymVisits(get(URL));

        // then
        assertThat(JsonPath.<Integer>read(body, "$.data.period.year")).isEqualTo(today.getYear());
        assertThat(JsonPath.<Integer>read(body, "$.data.period.month")).isEqualTo(today.getMonthValue());
        assertThat(JsonPath.<Integer>read(body, "$.data.totalGyms")).isZero();
        assertThat(JsonPath.<List<Object>>read(body, "$.data.gyms")).isEmpty();
    }

    @Test
    @DisplayName("연간이면 그 해의 기록을 모두 센다")
    void shouldCountWholeYear_whenPeriodIsYear() throws Exception {
        // given
        long gym = insertGym(true);
        int year = lastMonth.getYear();
        completed(me, gym, null, LocalDate.of(year, 1, 15));
        completed(me, gym, null, day(15));
        completed(me, gym, null, LocalDate.of(year - 1, 12, 15));

        // when
        String body = gymVisits(get(URL).param("period", "YEAR").param("year", String.valueOf(year)));

        // then
        Map<String, Object> visit = single(body, "$.data.gyms[?(@.gymId == " + gym + ")]");
        long expectedDays = lastMonth.getMonthValue() == 1 ? 1 : 2;
        assertThat(((Number) visit.get("visitCount")).longValue()).isEqualTo(expectedDays);
        assertThat(JsonPath.<Object>read(body, "$.data.period.month")).isNull();
    }

    @Test
    @DisplayName("미래 달·알 수 없는 기간·월간인데 연도만 준 요청은 400 이다")
    void shouldReject_whenPeriodInvalid() throws Exception {
        // given
        YearMonth nextMonth = YearMonth.now(SEOUL).plusMonths(1);

        // when & then
        mockMvc.perform(authorized(get(URL)
                        .param("year", String.valueOf(nextMonth.getYear()))
                        .param("month", String.valueOf(nextMonth.getMonthValue()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_FUTURE_PERIOD"));
        mockMvc.perform(authorized(get(URL).param("period", "ALL")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
        mockMvc.perform(authorized(get(URL).param("year", String.valueOf(lastMonth.getYear()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
    }

    private long locatedGym(String latitude, String longitude) {
        long gymId = insertGym(true);
        jdbcTemplate.update("UPDATE climbing_gyms SET latitude = ?, longitude = ?, region = ? WHERE gym_id = ?",
                latitude, longitude, "서울 강남구", gymId);
        return gymId;
    }

    private LocalDate day(int dayOfMonth) {
        return lastMonth.atDay(dayOfMonth);
    }

    private MockHttpServletRequestBuilder lastMonthParams() {
        return get(URL)
                .param("period", "MONTH")
                .param("year", String.valueOf(lastMonth.getYear()))
                .param("month", String.valueOf(lastMonth.getMonthValue()));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) throws Exception {
        return request.header("Authorization", bearerToken(me));
    }

    private String gymVisits(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(authorized(request))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static Map<String, Object> single(String body, String path) {
        List<Map<String, Object>> matches = JsonPath.read(body, path);
        assertThat(matches).hasSize(1);
        return matches.get(0);
    }

    private static List<Long> longs(String body, String path) {
        List<Number> values = JsonPath.read(body, path);
        return values.stream().map(Number::longValue).toList();
    }
}
