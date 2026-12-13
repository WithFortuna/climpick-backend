package com.limbing.limbing.rank.internal.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;
import com.limbing.limbing.support.rank.RankSeedSupport;

/**
 * 리더보드 내 점수 상세 (RANK-003 ⑤⑥).
 *
 * <p>표본 창은 레이팅과 같이 사용자 타임존(시드 사용자는 Asia/Seoul) 기준 최근 6개월이다. 날짜는 서울의 오늘에서
 * 달 단위로 계산하고 지난 달들은 15일로 잡아 UTC 와 서울의 날짜 차이에 흔들리지 않게 한다.
 */
@DisplayName("리더보드 내 점수 상세 통합 테스트")
class LeaderboardDetailIntegrationTest extends RankSeedSupport {

    private static final String URL = "/api/v1/ranks/leaderboard/me";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Test
    @DisplayName("영상 있는 매핑 완등만 반영하고 영상 없음·실패·미매핑·창 밖 기록은 뺀다")
    void shouldReflectOnlyVideoMappedCompletions_whenOtherRecordsExist() throws Exception {
        // given
        long userId = insertUser();
        insertRating(userId, "500.0", 3);
        long gym = insertGym(true);
        long otherGym = insertGym(true);
        long unmappedOnlyGym = insertGym(true);
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        long v2 = insertMappedDifficulty(gym, "V2", 2, "V2");
        long v3 = insertMappedDifficulty(otherGym, "V3", 3, "V3");
        long unmapped = insertUnmappedDifficulty(unmappedOnlyGym, "?", 1);

        long highest = completed(userId, gym, v5, todaySeoul());
        long middle = completed(userId, otherGym, v3, monthsAgo(2));
        long lowest = completed(userId, gym, v2, monthsAgo(1));
        completed(userId, unmappedOnlyGym, unmapped, todaySeoul());
        completedWithoutVideo(userId, gym, v5, todaySeoul());
        failed(userId, gym, v5, todaySeoul());
        completed(userId, gym, v5, todaySeoul().minusMonths(7));

        // when
        String body = detail(userId, null, 20);

        // then
        assertThat(JsonPath.<Boolean>read(body, "$.data.rating.available")).isTrue();
        assertThat(JsonPath.<Double>read(body, "$.data.rating.value")).isEqualTo(500.0);
        assertThat(JsonPath.<Integer>read(body, "$.data.rating.sampleCount")).isEqualTo(3);
        assertThat(JsonPath.<Integer>read(body, "$.data.rating.maxSampleSize")).isEqualTo(200);
        assertThat(longs(body, "$.data.records[*].recordId")).containsExactly(highest, middle, lowest);
        assertThat(longs(body, "$.data.records[*].score"))
                .containsExactly((long) scoreValueOf("V5"), (long) scoreValueOf("V3"), (long) scoreValueOf("V2"));
        assertThat(JsonPath.<String>read(body, "$.data.records[0].difficultyName")).isEqualTo("V5");
        assertThat(JsonPath.<String>read(body, "$.data.records[0].gymName")).isEqualTo(gymNameOf(gym));
        assertThat(JsonPath.<Integer>read(body, "$.data.records[0].gymId").longValue()).isEqualTo(gym);
        assertThat(JsonPath.<String>read(body, "$.data.records[0].thumbnailUrl")).endsWith("-thumb");
        assertThat(JsonPath.<String>read(body, "$.data.highestDifficulty.name")).isEqualTo("V5");
        assertThat(JsonPath.<Integer>read(body, "$.data.highestDifficulty.standardDifficultyId").longValue())
                .isEqualTo(standardDifficultyId("V5"));
        assertThat(JsonPath.<Integer>read(body, "$.data.visitedGymCount")).isEqualTo(2);
        String list = mockMvc.perform(get("/api/v1/ranks/leaderboard").header("Authorization", bearerToken(userId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(body, "$.data.rank")).isNotNull()
                .isEqualTo(JsonPath.<Integer>read(list, "$.data.me.rank"));
        assertThat(JsonPath.<Integer>read(body, "$.data.sameTierRank")).isNotNull()
                .isEqualTo(JsonPath.<Integer>read(list, "$.data.me.sameTierRank"));
        assertThat(JsonPath.<Integer>read(body, "$.data.total").longValue())
                .isEqualTo(JsonPath.<Integer>read(list, "$.data.total").longValue());
        assertThat(JsonPath.<Boolean>read(body, "$.data.hasNext")).isFalse();
    }

    @Test
    @DisplayName("상위 200개만 반영하고 방문 암장 수는 절단 전 표본 전체로 센다")
    void shouldCutAtTwoHundred_whenMoreSamplesExist() throws Exception {
        // given
        long userId = insertUser();
        insertRating(userId, "1000.0", 200);
        long gym = insertGym(true);
        long lowGym = insertGym(true);
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        long v0 = insertMappedDifficulty(lowGym, "V0", 0, "V0");
        for (int index = 0; index < 200; index++) {
            completed(userId, gym, v5, todaySeoul().minusDays(index % 120));
        }
        long cutOff = completed(userId, lowGym, v0, todaySeoul());

        // when
        List<Long> recordIds = new ArrayList<>();
        String cursor = null;
        String body;
        do {
            body = detail(userId, cursor, 50);
            recordIds.addAll(longs(body, "$.data.records[*].recordId"));
            cursor = JsonPath.read(body, "$.data.nextCursor");
        } while (JsonPath.<Boolean>read(body, "$.data.hasNext"));

        // then
        assertThat(JsonPath.<Integer>read(body, "$.data.rating.sampleCount")).isEqualTo(200);
        assertThat(recordIds).hasSize(200).doesNotHaveDuplicates().doesNotContain(cutOff);
        assertThat(JsonPath.<Integer>read(body, "$.data.visitedGymCount")).isEqualTo(2);
        List<Double> trend = ratings(body);
        assertThat(trend.get(trend.size() - 1)).isEqualTo(rating(200L * scoreValueOf("V5"), 201));
    }

    @Test
    @DisplayName("월별 추이는 창이 걸친 달 전부를 오래된 달부터 싣고 칸마다 그 달 말로 끝나는 6개월 창의 레이팅이다")
    void shouldRateEachMonthEnd_whenSamplesSpanBeyondWindow() throws Exception {
        // given
        long userId = insertUser();
        insertRating(userId, "300.0", 5);
        long gym = insertGym(true);
        long v4 = insertMappedDifficulty(gym, "V4", 4, "V4");
        long v1 = insertMappedDifficulty(gym, "V1", 1, "V1");
        LocalDate windowStart = todaySeoul().minusMonths(6);
        completed(userId, gym, v4, monthsAgo(8));
        completed(userId, gym, v1, windowStart);
        completed(userId, gym, v4, monthsAgo(5));
        completed(userId, gym, v1, monthsAgo(3));
        completed(userId, gym, v4, todaySeoul());
        completed(userId, gym, v1, todaySeoul());

        // when
        String body = detail(userId, null, 20);

        // then
        YearMonth current = YearMonth.from(todaySeoul());
        List<String> expectedMonths = new ArrayList<>();
        for (int monthsAgo = 6; monthsAgo >= 0; monthsAgo--) {
            expectedMonths.add(current.minusMonths(monthsAgo).toString());
        }
        assertThat(JsonPath.<List<String>>read(body, "$.data.monthlyTrend[*].yearMonth"))
                .containsExactlyElementsOf(expectedMonths);
        long v4Score = scoreValueOf("V4");
        long v1Score = scoreValueOf("V1");
        // 8개월 전 V4 는 3개월 전 말일 창까지 들어 있다가 2개월 전 말일 창부터 빠진다
        assertThat(ratings(body)).containsExactly(
                rating(v4Score + v1Score, 2),
                rating(2 * v4Score + v1Score, 3),
                rating(2 * v4Score + v1Score, 3),
                rating(2 * v4Score + 2 * v1Score, 4),
                rating(v4Score + 2 * v1Score, 3),
                rating(v4Score + 2 * v1Score, 3),
                rating(2 * v4Score + 3 * v1Score, 5));
        assertThat(JsonPath.<Integer>read(body, "$.data.rating.sampleCount")).isEqualTo(5);
    }

    @Test
    @DisplayName("그 달 말 창에 표본이 없던 달의 레이팅은 null 이다")
    void shouldReturnNullRating_whenMonthEndWindowHasNoSample() throws Exception {
        // given
        long userId = insertUser();
        insertRating(userId, "22.5", 1);
        long gym = insertGym(true);
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        completed(userId, gym, v5, todaySeoul());

        // when
        String body = detail(userId, null, 20);

        // then
        assertThat(ratings(body)).containsExactly(
                null, null, null, null, null, null, rating(scoreValueOf("V5"), 1));
    }

    @Test
    @DisplayName("기록 목록은 점수 → 등반일 → 기록 ID 내림차순으로 커서를 따라 이어진다")
    void shouldPageRecordsInSampleOrder_whenCursorFollowed() throws Exception {
        // given
        long userId = insertUser();
        insertRating(userId, "400.0", 4);
        long gym = insertGym(true);
        long v6 = insertMappedDifficulty(gym, "V6", 6, "V6");
        long v3 = insertMappedDifficulty(gym, "V3", 3, "V3");
        long olderV6 = completed(userId, gym, v6, monthsAgo(1));
        long newerV6 = completed(userId, gym, v6, todaySeoul());
        long sameDayFirstV3 = completed(userId, gym, v3, monthsAgo(2));
        long sameDaySecondV3 = completed(userId, gym, v3, monthsAgo(2));

        // when
        String page1 = detail(userId, null, 2);
        String page2 = detail(userId, JsonPath.read(page1, "$.data.nextCursor"), 2);

        // then
        assertThat(JsonPath.<Boolean>read(page1, "$.data.hasNext")).isTrue();
        assertThat(longs(page1, "$.data.records[*].recordId")).containsExactly(newerV6, olderV6);
        assertThat(longs(page2, "$.data.records[*].recordId")).containsExactly(sameDaySecondV3, sameDayFirstV3);
        assertThat(JsonPath.<Boolean>read(page2, "$.data.hasNext")).isFalse();
        assertThat(JsonPath.<Object>read(page2, "$.data.nextCursor")).isNull();
    }

    @Test
    @DisplayName("언랭크 사용자는 200 으로 순위 없이 빈 추이와 빈 기록 목록을 받는다")
    void shouldReturnEmptyDetail_whenUserUnranked() throws Exception {
        // given
        long userId = insertUser();
        insertUnratedStat(userId);
        long gym = insertGym(true);
        long v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
        completed(userId, gym, v5, todaySeoul());

        // when
        String body = detail(userId, null, 20);

        // then
        assertThat(JsonPath.<Boolean>read(body, "$.data.rating.available")).isFalse();
        assertThat(JsonPath.<Object>read(body, "$.data.rating.value")).isNull();
        assertThat(JsonPath.<Object>read(body, "$.data.rank")).isNull();
        assertThat(JsonPath.<Object>read(body, "$.data.sameTierRank")).isNull();
        assertThat(JsonPath.<Object>read(body, "$.data.highestDifficulty")).isNull();
        assertThat(JsonPath.<List<Object>>read(body, "$.data.monthlyTrend")).isEmpty();
        assertThat(JsonPath.<List<Object>>read(body, "$.data.records")).isEmpty();
    }

    private LocalDate todaySeoul() {
        return LocalDate.now(SEOUL);
    }

    private LocalDate monthsAgo(int months) {
        return YearMonth.from(todaySeoul()).minusMonths(months).atDay(15);
    }

    private String detail(long userId, String cursor, int size) throws Exception {
        var request = get(URL)
                .param("size", String.valueOf(size))
                .header("Authorization", bearerToken(userId));
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static List<Double> ratings(String body) {
        List<Number> values = JsonPath.read(body, "$.data.monthlyTrend[*].rating");
        return values.stream().map(value -> value == null ? null : value.doubleValue()).toList();
    }

    /** 공식 자체는 RatingCalculatorTest 가 손계산 상수로 검증한다. 여기서는 창마다 고른 표본이 맞는지만 본다. */
    private static Double rating(long topScoreSum, int completedRecordCount) {
        return RatingFormula.calculate(topScoreSum, completedRecordCount).doubleValue();
    }

    private static List<Long> longs(String body, String path) {
        List<Number> values = JsonPath.read(body, path);
        return values.stream().map(Number::longValue).toList();
    }
}
