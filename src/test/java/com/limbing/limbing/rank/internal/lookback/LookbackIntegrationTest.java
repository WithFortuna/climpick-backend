package com.limbing.limbing.rank.internal.lookback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.limbing.limbing.support.rank.RankSeedSupport;

@DisplayName("톺아보기(RANK-004) 통합 테스트")
class LookbackIntegrationTest extends RankSeedSupport {

    private static final String LIST = "/api/v1/ranks/lookback";
    private static final String DETAIL = "/api/v1/ranks/lookback/me";
    private static final String FILTERS = "/api/v1/ranks/lookback/filters";

    @Autowired
    private StringRedisTemplate redisTemplate;

    private long gym;
    private long v3;
    private long v5;

    /** 순위는 필터 조합마다 10분 캐시된다. 테스트끼리 같은 키를 보지 않도록 매번 비운다. */
    @BeforeEach
    void setUp() {
        Set<String> keys = redisTemplate.keys("rank:lookback:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
        gym = insertGym(true);
        v3 = insertMappedDifficulty(gym, "V3", 3, "V3");
        v5 = insertMappedDifficulty(gym, "V5", 5, "V5");
    }

    @Nested
    @DisplayName("레이팅 집계")
    class Aggregation {

        @Test
        @DisplayName("기간 안 표본 전부의 Σ 배점과 건수로 레이팅을 내고 영상 없음·실패·미매핑·삭제 기록은 세지 않는다")
        void shouldRateWithAllSamples_whenInvalidRecordsMixed() throws Exception {
            // given
            long me = insertUser();
            long unmapped = insertUnmappedDifficulty(gym, "미매핑", 9);
            completed(me, gym, v3, dayThisMonth(1));
            completed(me, gym, v3, dayThisMonth(2));
            completed(me, gym, v5, dayThisMonth(3));
            completedWithoutVideo(me, gym, v5, dayThisMonth(3));
            failed(me, gym, v5, dayThisMonth(3));
            completed(me, gym, unmapped, dayThisMonth(3));
            softDelete(completed(me, gym, v5, dayThisMonth(4)));
            long scoreSum = 2L * scoreValueOf("V3") + scoreValueOf("V5");

            // when
            String body = getJson(request(LIST, me).param("scope", "FOLLOWING"));

            // then
            assertThat(longAt(body, "$.data.rows[0].userId")).isEqualTo(me);
            assertThat(decimalAt(body, "$.data.rows[0].rating.value")).isEqualByComparingTo(expectedRating(scoreSum, 3));
            assertThat((Integer) JsonPath.read(body, "$.data.rows[0].rating.sampleCount")).isEqualTo(3);
            assertThat((Object) JsonPath.read(body, "$.data.rows[0].rating.maxSampleSize")).isNull();
            assertThat(decimalAt(body, "$.data.me.rating.value")).isEqualByComparingTo(expectedRating(scoreSum, 3));
            assertThat(longAt(body, "$.data.me.rank")).isEqualTo(1);
        }

        @Test
        @DisplayName("동점은 같은 순위이고 다음 순위는 동순위 인원만큼 건너뛴다")
        void shouldAssignCompetitionRanks_whenScoresTie() throws Exception {
            // given
            long leader = insertUser();
            long tiedA = insertUser();
            long tiedB = insertUser();
            long last = insertUser();
            long crew = insertCrew(leader);
            addCrewMember(crew, tiedA);
            addCrewMember(crew, tiedB);
            addCrewMember(crew, last);
            completed(leader, gym, v5, dayThisMonth(1));
            completed(leader, gym, v5, dayThisMonth(1));
            completed(tiedA, gym, v5, dayThisMonth(1));
            completed(tiedB, gym, v5, dayThisMonth(2));
            completed(last, gym, v3, dayThisMonth(1));

            // when
            String body = getJson(request(LIST, leader).param("scope", "CREW").param("crewId", String.valueOf(crew)));

            // then
            assertThat(longsAt(body, "$.data.rows[*].userId"))
                    .containsExactly(leader, Math.min(tiedA, tiedB), Math.max(tiedA, tiedB), last);
            assertThat(longsAt(body, "$.data.rows[*].rank")).containsExactly(1L, 2L, 2L, 4L);
            assertThat(longAt(body, "$.data.total")).isEqualTo(4);
        }

        @Test
        @DisplayName("월 기간은 그 달 1일을 포함하고 전달 말일을 제외한다")
        void shouldIncludeFirstDayAndExcludePreviousMonth_whenPeriodIsMonth() throws Exception {
            // given
            long me = insertUser();
            YearMonth month = thisMonth();
            completed(me, gym, v3, month.atDay(1));
            completed(me, gym, v5, month.minusMonths(1).atEndOfMonth());

            // when
            String monthly = getJson(request(LIST, me).param("scope", "FOLLOWING").param("period", "MONTH")
                    .param("year", String.valueOf(month.getYear()))
                    .param("month", String.valueOf(month.getMonthValue())));
            String all = getJson(request(LIST, me).param("scope", "FOLLOWING"));

            // then
            assertThat((Integer) JsonPath.read(monthly, "$.data.me.rating.sampleCount")).isEqualTo(1);
            assertThat(decimalAt(monthly, "$.data.me.rating.value"))
                    .isEqualByComparingTo(expectedRating(scoreValueOf("V3"), 1));
            assertThat((Integer) JsonPath.read(all, "$.data.me.rating.sampleCount")).isEqualTo(2);
            assertThat((List<String>) JsonPath.read(monthly, "$.data.filterSummary"))
                    .containsExactly(month.getYear() + "년 " + month.getMonthValue() + "월", "팔로잉");
        }

        @Test
        @DisplayName("올해 기간은 1월 1일을 포함하고 작년 12월 31일을 제외한다")
        void shouldIncludeJanuaryFirstAndExcludeLastYear_whenPeriodIsYear() throws Exception {
            // given
            long me = insertUser();
            int thisYear = today().getYear();
            completed(me, gym, v3, LocalDate.of(thisYear, 1, 1));
            completed(me, gym, v5, LocalDate.of(thisYear - 1, 12, 31));

            // when
            String body = getJson(request(LIST, me).param("scope", "FOLLOWING").param("period", "YEAR"));

            // then
            assertThat((Integer) JsonPath.read(body, "$.data.me.rating.sampleCount")).isEqualTo(1);
            assertThat((List<String>) JsonPath.read(body, "$.data.filterSummary"))
                    .containsExactly(thisYear + "년", "팔로잉");
        }

        @Test
        @DisplayName("V3 두 건과 V1 한 건의 레이팅은 손으로 계산한 60.2 다")
        void shouldMatchHandComputedRating_whenTwoV3AndOneV1() throws Exception {
            // given — V69 배점 V3=450, V1=245. (450×2 + 245 + 2000×(1 − 0.99³)) ÷ 20
            //          = (1145 + 2000 × 0.029701) ÷ 20 = 1204.402 ÷ 20 = 60.2201 → 60.2
            long me = insertUser();
            long v1 = insertMappedDifficulty(gym, "V1", 1, "V1");
            completed(me, gym, v3, dayThisMonth(1));
            completed(me, gym, v3, dayThisMonth(2));
            completed(me, gym, v1, dayThisMonth(3));

            // when
            String body = getJson(request(LIST, me).param("scope", "FOLLOWING"));

            // then
            assertThat(scoreValueOf("V3")).isEqualTo(450);
            assertThat(scoreValueOf("V1")).isEqualTo(245);
            assertThat(decimalAt(body, "$.data.me.rating.value")).isEqualByComparingTo("60.2");
            assertThat((Integer) JsonPath.read(body, "$.data.me.rating.sampleCount")).isEqualTo(3);
        }

        @Test
        @DisplayName("탈퇴한 사용자는 행과 모집단 인원에서 빠진다")
        void shouldExcludeWithdrawnUsers_whenRanking() throws Exception {
            // given
            long me = insertUser();
            long gone = insertUser();
            follow(me, gone);
            completed(me, gym, v3, dayThisMonth(1));
            completed(gone, gym, v5, dayThisMonth(1));
            withdraw(gone);

            // when
            String body = getJson(request(LIST, me).param("scope", "FOLLOWING"));

            // then
            assertThat(longsAt(body, "$.data.rows[*].userId")).containsExactly(me);
            assertThat(longAt(body, "$.data.me.rank")).isEqualTo(1);
            assertThat(longAt(body, "$.data.total")).isEqualTo(1);
        }

        @Test
        @DisplayName("기간 안 표본이 없으면 내 순위는 없고 UNRANKED 이다")
        void shouldMarkUnranked_whenNoSamplesInPeriod() throws Exception {
            // given
            long me = insertUser();
            long friend = insertUser();
            follow(me, friend);
            completed(friend, gym, v3, dayThisMonth(1));
            completedWithoutVideo(me, gym, v3, dayThisMonth(1));

            // when & then
            mockMvc.perform(request(LIST, me).param("scope", "FOLLOWING"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.me.rank").isEmpty())
                    .andExpect(jsonPath("$.data.me.excludedReason").value("UNRANKED"))
                    .andExpect(jsonPath("$.data.me.rating.available").value(false))
                    .andExpect(jsonPath("$.data.rows.length()").value(1))
                    .andExpect(jsonPath("$.data.total").value(1));
        }
    }

    @Nested
    @DisplayName("기간·범위 검증")
    class Validation {

        @Test
        @DisplayName("미래 달은 400 RANK_FUTURE_PERIOD 이다")
        void shouldRejectFutureMonth_whenPeriodIsMonth() throws Exception {
            // given
            long me = insertUser();
            YearMonth next = thisMonth().plusMonths(1);

            // when & then
            mockMvc.perform(request(LIST, me).param("period", "MONTH")
                            .param("year", String.valueOf(next.getYear()))
                            .param("month", String.valueOf(next.getMonthValue())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("RANK_FUTURE_PERIOD"));
        }

        @Test
        @DisplayName("월 기간에 연·월이 없거나 모르는 조건 코드·범위면 400 RANK_INVALID_FILTER 이다")
        void shouldRejectInvalidFilter_whenParametersInconsistent() throws Exception {
            // given
            long me = insertUser();

            // when & then
            mockMvc.perform(request(LIST, me).param("period", "MONTH"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
            mockMvc.perform(request(LIST, me).param("ageBand", "AGE_99S"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
            mockMvc.perform(request(LIST, me).param("scope", "CREW"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
            mockMvc.perform(request(DETAIL, me).param("unit", "HOUR"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
        }

        @Test
        @DisplayName("크루 활동 멤버가 아니면 크루 범위는 403 이다")
        void shouldForbidCrewScope_whenViewerNotActiveMember() throws Exception {
            // given
            long leader = insertUser();
            long outsider = insertUser();
            long leftMember = insertUser();
            long crew = insertCrew(leader);
            addCrewMember(crew, leftMember, "LEFT");

            // when & then
            mockMvc.perform(request(LIST, outsider).param("scope", "CREW").param("crewId", String.valueOf(crew)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("RANK_CREW_FORBIDDEN"));
            mockMvc.perform(request(DETAIL, leftMember).param("scope", "CREW").param("crewId", String.valueOf(crew)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("RANK_CREW_FORBIDDEN"));
        }

        @Test
        @DisplayName("크루 범위는 현재 활동 멤버만 세고 요약에 크루 이름을 싣는다")
        void shouldRankOnlyActiveMembers_whenScopeIsCrew() throws Exception {
            // given
            long leader = insertUser();
            long member = insertUser();
            long leftMember = insertUser();
            long crew = insertCrew(leader);
            addCrewMember(crew, member);
            addCrewMember(crew, leftMember, "LEFT");
            completed(leader, gym, v3, dayThisMonth(1));
            completed(member, gym, v5, dayThisMonth(1));
            completed(leftMember, gym, v5, dayThisMonth(1));
            completed(leftMember, gym, v5, dayThisMonth(2));
            String crewName = jdbcTemplate.queryForObject("SELECT name FROM crews WHERE id = ?", String.class, crew);

            // when
            String body = getJson(request(LIST, leader).param("scope", "CREW").param("crewId", String.valueOf(crew))
                    .param("period", "YEAR"));

            // then
            assertThat(longsAt(body, "$.data.rows[*].userId")).containsExactly(member, leader);
            assertThat((List<String>) JsonPath.read(body, "$.data.filterSummary"))
                    .containsExactly(today().getYear() + "년", "크루 " + crewName);
        }

        @Test
        @DisplayName("팔로잉 범위는 내가 팔로우하는 사용자와 나만 센다")
        void shouldIncludeMeAndFollowees_whenScopeIsFollowing() throws Exception {
            // given
            long me = insertUser();
            long followee = insertUser();
            long stranger = insertUser();
            long follower = insertUser();
            follow(me, followee);
            follow(follower, me);
            completed(me, gym, v3, dayThisMonth(1));
            completed(followee, gym, v5, dayThisMonth(1));
            completed(stranger, gym, v5, dayThisMonth(1));
            completed(follower, gym, v5, dayThisMonth(1));

            // when
            String body = getJson(request(LIST, me).param("scope", "FOLLOWING"));

            // then
            assertThat(longsAt(body, "$.data.rows[*].userId")).containsExactly(followee, me);
            assertThat(longAt(body, "$.data.me.rank")).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("조건 필터")
    class AttributeFilter {

        @Test
        @DisplayName("나이는 출생 연도로, 리치는 팔 길이 − 키로 구간을 판정한다")
        void shouldFilterByAgeAndApeIndex_whenBandsApplied() throws Exception {
            // given
            int thisYear = today().getYear();
            long me = insertUser(new Attributes("MALE", 170, 175, thisYear - 25, 65));
            long twentiesMinus = insertUser(new Attributes("MALE", 170, 165, thisYear - 29, 65));
            long thirtiesPlus = insertUser(new Attributes("MALE", 170, 175, thisYear - 30, 65));
            long unknownAge = insertUser(new Attributes("MALE", 170, 175, null, 65));
            for (long user : List.of(twentiesMinus, thirtiesPlus, unknownAge)) {
                follow(me, user);
                completed(user, gym, v5, dayThisMonth(1));
            }
            completed(me, gym, v3, dayThisMonth(1));

            // when
            String twenties = getJson(request(LIST, me).param("scope", "FOLLOWING").param("ageBand", "AGE_20S"));
            String plusReach = getJson(request(LIST, me).param("scope", "FOLLOWING").param("reachBand", "REACH_PLUS"));

            // then
            assertThat(longsAt(twenties, "$.data.rows[*].userId")).containsExactly(twentiesMinus, me);
            assertThat((List<String>) JsonPath.read(twenties, "$.data.filterSummary"))
                    .containsExactly("전체 기간", "팔로잉", "20대");
            assertThat(longsAt(plusReach, "$.data.rows[*].userId"))
                    .containsExactlyInAnyOrder(thirtiesPlus, unknownAge, me);
        }

        @Test
        @DisplayName("켜진 조건의 내 속성이 비어 있으면 나는 빠지고 MISSING_ATTRIBUTE 이며 남의 순위는 보인다")
        void shouldExcludeMeWithMissingAttribute_whenMyAttributeIsNull() throws Exception {
            // given
            int thisYear = today().getYear();
            long me = insertUser(new Attributes("MALE", 170, null, null, null));
            long other = insertUser(new Attributes("MALE", 170, 180, thisYear - 22, 70));
            follow(me, other);
            completed(me, gym, v5, dayThisMonth(1));
            completed(other, gym, v3, dayThisMonth(1));

            // when
            String body = getJson(request(DETAIL, me).param("scope", "FOLLOWING").param("ageBand", "AGE_20S"));
            String list = getJson(request(LIST, me).param("scope", "FOLLOWING").param("ageBand", "AGE_20S"));

            // then
            assertThat((Object) JsonPath.read(list, "$.data.me.rank")).isNull();
            assertThat((String) JsonPath.read(list, "$.data.me.excludedReason")).isEqualTo("MISSING_ATTRIBUTE");
            assertThat((Boolean) JsonPath.read(list, "$.data.me.rating.available")).isTrue();
            assertThat(longsAt(list, "$.data.rows[*].userId")).containsExactly(other);
            assertThat((String) JsonPath.read(body, "$.data.excludedReason")).isEqualTo("MISSING_ATTRIBUTE");
        }

        @Test
        @DisplayName("내 속성이 구간 밖이면 순위가 없고 OUT_OF_FILTER 이며 요약은 나이 → 성별 순이다")
        void shouldMarkOutOfFilter_whenMyAttributeOutsideBand() throws Exception {
            // given
            int thisYear = today().getYear();
            long me = insertUser(new Attributes("FEMALE", 160, 160, thisYear - 35, 50));
            long other = insertUser(new Attributes("FEMALE", 160, 160, thisYear - 25, 50));
            follow(me, other);
            completed(me, gym, v5, dayThisMonth(1));
            completed(other, gym, v3, dayThisMonth(1));

            // when
            String body = getJson(request(LIST, me).param("scope", "FOLLOWING").param("ageBand", "AGE_20S")
                    .param("gender", "FEMALE"));

            // then
            assertThat((Object) JsonPath.read(body, "$.data.me.rank")).isNull();
            assertThat((String) JsonPath.read(body, "$.data.me.excludedReason")).isEqualTo("OUT_OF_FILTER");
            assertThat((Boolean) JsonPath.read(body, "$.data.me.rating.available")).isTrue();
            assertThat(longsAt(body, "$.data.rows[*].userId")).containsExactly(other);
            assertThat((List<String>) JsonPath.read(body, "$.data.filterSummary"))
                    .containsExactly("전체 기간", "팔로잉", "20대", "여자");
        }
    }

    @Nested
    @DisplayName("행 표시·페이지")
    class Rows {

        @Test
        @DisplayName("행과 내 카드의 홈짐은 지정 홈짐(비활성 암장이어도), 지정이 없으면 완등 최다 암장으로 고른다")
        void shouldResolveDesignatedOrMostCompletedGym_whenRowsAndMeCardBuilt() throws Exception {
            // given - 홈짐 완등 수는 영상 유무를 따지지 않는다(USER-008)
            long otherGym = insertGym(true);
            long closedGym = insertGym(false);
            long me = insertUser();
            long friend = insertUser();
            follow(me, friend);
            completed(me, gym, v5, dayThisMonth(1));
            completedWithoutVideo(me, otherGym, null, dayThisMonth(1));
            completedWithoutVideo(me, otherGym, null, dayThisMonth(1));
            setHomeGym(friend, closedGym);
            completed(friend, gym, v3, dayThisMonth(1));

            // when & then
            mockMvc.perform(request(LIST, me).param("scope", "FOLLOWING"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.rows[0].userId").value(me))
                    .andExpect(jsonPath("$.data.rows[0].homeGymName").value(gymNameOf(otherGym)))
                    .andExpect(jsonPath("$.data.rows[1].userId").value(friend))
                    .andExpect(jsonPath("$.data.rows[1].homeGymName").value(gymNameOf(closedGym)))
                    .andExpect(jsonPath("$.data.me.homeGymName").value(gymNameOf(otherGym)));
        }

        @Test
        @DisplayName("차단 관계인 행은 순위·레이팅을 남기고 신원을 가린다")
        void shouldMaskIdentity_whenBlockedEitherDirection() throws Exception {
            // given
            long me = insertUser();
            long blocker = insertUser();
            long friend = insertUser();
            follow(me, blocker);
            follow(me, friend);
            block(blocker, me);
            setHomeGym(friend, gym);
            insertRating(blocker, "900.0", 10);
            insertRating(friend, "900.0", 10);
            completed(blocker, gym, v5, dayThisMonth(1));
            completed(friend, gym, v3, dayThisMonth(1));

            // when & then
            mockMvc.perform(request(LIST, me).param("scope", "FOLLOWING"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.rows[0].userId").value(blocker))
                    .andExpect(jsonPath("$.data.rows[0].rank").value(1))
                    .andExpect(jsonPath("$.data.rows[0].blocked").value(true))
                    .andExpect(jsonPath("$.data.rows[0].nickname").isEmpty())
                    .andExpect(jsonPath("$.data.rows[0].profileUrl").isEmpty())
                    .andExpect(jsonPath("$.data.rows[0].tier").isEmpty())
                    .andExpect(jsonPath("$.data.rows[0].rating.available").value(true))
                    .andExpect(jsonPath("$.data.rows[1].userId").value(friend))
                    .andExpect(jsonPath("$.data.rows[1].blocked").value(false))
                    .andExpect(jsonPath("$.data.rows[1].nickname").value(nicknameOf(friend)))
                    .andExpect(jsonPath("$.data.rows[1].homeGymName").value(gymNameOf(gym)))
                    .andExpect(jsonPath("$.data.rows[1].tier.tier").value("GOLD"))
                    .andExpect(jsonPath("$.data.rows[1].tier.division").value(2))
                    .andExpect(jsonPath("$.data.rows[1].tier.floor").value(900))
                    .andExpect(jsonPath("$.data.rows[1].tier.nextFloor").value(1200))
                    .andExpect(jsonPath("$.data.rows[1].tier.pointsToNext").value(300));
        }

        @Test
        @DisplayName("커서로 이어 받은 페이지는 빠짐·중복 없이 전체 순서와 같다")
        void shouldContinueWithoutGapOrDuplicate_whenPagingWithCursor() throws Exception {
            // given
            long leader = insertUser();
            long crew = insertCrew(leader);
            completed(leader, gym, v3, dayThisMonth(1));
            List<Long> members = new ArrayList<>(List.of(leader));
            for (int index = 0; index < 4; index++) {
                long member = insertUser();
                addCrewMember(crew, member);
                completed(member, gym, index % 2 == 0 ? v5 : v3, dayThisMonth(1));
                members.add(member);
            }
            String full = getJson(crewRequest(leader, crew).param("size", "50"));

            // when
            List<Long> paged = new ArrayList<>();
            String cursor = null;
            List<Boolean> hasNexts = new ArrayList<>();
            do {
                MockHttpServletRequestBuilder page = crewRequest(leader, crew).param("size", "2");
                if (cursor != null) {
                    page.param("cursor", cursor);
                }
                String body = getJson(page);
                paged.addAll(longsAt(body, "$.data.rows[*].userId"));
                hasNexts.add(JsonPath.read(body, "$.data.hasNext"));
                cursor = JsonPath.read(body, "$.data.nextCursor");
            } while (cursor != null);

            // then
            assertThat(paged).containsExactlyElementsOf(longsAt(full, "$.data.rows[*].userId"));
            assertThat(paged).containsExactlyInAnyOrderElementsOf(members);
            assertThat(hasNexts).containsExactly(true, true, false);
        }

        @Test
        @DisplayName("size 가 범위 밖이면 거부하지 않고 1~50 으로 맞춘다")
        void shouldClampPageSize_whenSizeOutOfRange() throws Exception {
            // given
            long me = insertUser();
            long friend = insertUser();
            follow(me, friend);
            completed(me, gym, v3, dayThisMonth(1));
            completed(friend, gym, v5, dayThisMonth(1));

            // when
            String tooSmall = getJson(request(LIST, me).param("scope", "FOLLOWING").param("size", "0"));
            String tooLarge = getJson(request(LIST, me).param("scope", "FOLLOWING").param("size", "51"));

            // then
            assertThat(longsAt(tooSmall, "$.data.rows[*].userId")).containsExactly(friend);
            assertThat((Boolean) JsonPath.read(tooSmall, "$.data.hasNext")).isTrue();
            assertThat(longsAt(tooLarge, "$.data.rows[*].userId")).containsExactly(friend, me);
        }

        @Test
        @DisplayName("페이지 경계를 넘는 동점도 경쟁 순위(1·2·2·2·5)를 유지한다")
        void shouldKeepCompetitionRanks_whenTieCrossesPageBoundary() throws Exception {
            // given
            long leader = insertUser();
            long crew = insertCrew(leader);
            completed(leader, gym, v5, dayThisMonth(1));
            completed(leader, gym, v5, dayThisMonth(1));
            List<Long> tied = new ArrayList<>();
            for (int index = 0; index < 3; index++) {
                long member = insertUser();
                addCrewMember(crew, member);
                completed(member, gym, v5, dayThisMonth(1));
                tied.add(member);
            }
            long last = insertUser();
            addCrewMember(crew, last);
            completed(last, gym, v3, dayThisMonth(1));

            // when
            List<Long> ranks = new ArrayList<>();
            List<Long> userIds = new ArrayList<>();
            String cursor = null;
            do {
                MockHttpServletRequestBuilder page = crewRequest(leader, crew).param("size", "2");
                if (cursor != null) {
                    page.param("cursor", cursor);
                }
                String body = getJson(page);
                ranks.addAll(longsAt(body, "$.data.rows[*].rank"));
                userIds.addAll(longsAt(body, "$.data.rows[*].userId"));
                cursor = JsonPath.read(body, "$.data.nextCursor");
            } while (cursor != null);

            // then
            assertThat(ranks).containsExactly(1L, 2L, 2L, 2L, 5L);
            assertThat(userIds).containsExactly(leader, tied.get(0), tied.get(1), tied.get(2), last);
        }

        @Test
        @DisplayName("다른 사람이 채운 캐시를 읽어도 차단 마스킹·팔로잉 모집단·내 카드는 보는 사람 기준이다")
        void shouldApplyViewerSpecificView_whenCacheWarmedByAnotherViewer() throws Exception {
            // given
            long viewerA = insertUser();
            long viewerB = insertUser();
            long rankedX = insertUser();
            long rankedY = insertUser();
            long crew = insertCrew(viewerA);
            addCrewMember(crew, viewerB);
            addCrewMember(crew, rankedX);
            block(viewerB, rankedX);
            follow(viewerA, rankedX);
            follow(viewerB, rankedY);
            completed(rankedX, gym, v5, dayThisMonth(1));
            completed(rankedX, gym, v5, dayThisMonth(2));
            completed(rankedY, gym, v5, dayThisMonth(1));
            completed(rankedY, gym, v5, dayThisMonth(2));
            completed(viewerA, gym, v3, dayThisMonth(1));
            completed(viewerB, gym, v3, dayThisMonth(1));
            completed(viewerB, gym, v3, dayThisMonth(2));
            String warmedCrew = getJson(crewRequest(viewerA, crew));
            getJson(request(LIST, viewerA).param("scope", "FOLLOWING"));

            // when
            String crewAsB = getJson(crewRequest(viewerB, crew));
            String followingAsB = getJson(request(LIST, viewerB).param("scope", "FOLLOWING"));

            // then
            assertThat((Boolean) JsonPath.read(warmedCrew, "$.data.rows[0].blocked")).isFalse();
            assertThat((String) JsonPath.read(warmedCrew, "$.data.rows[0].nickname")).isEqualTo(nicknameOf(rankedX));
            assertThat(longAt(crewAsB, "$.data.rows[0].userId")).isEqualTo(rankedX);
            assertThat((Boolean) JsonPath.read(crewAsB, "$.data.rows[0].blocked")).isTrue();
            assertThat((Object) JsonPath.read(crewAsB, "$.data.rows[0].nickname")).isNull();
            assertThat(longAt(crewAsB, "$.data.me.userId")).isEqualTo(viewerB);
            assertThat(longAt(crewAsB, "$.data.me.rank")).isEqualTo(2);
            assertThat(longsAt(followingAsB, "$.data.rows[*].userId")).containsExactly(rankedY, viewerB);
        }

        @Test
        @DisplayName("계산한 순위는 캐시되어 같은 필터의 다음 조회가 캐시에서 읽힌다")
        void shouldServeCachedRanking_whenSameFilterQueriedAgain() throws Exception {
            // given
            long me = insertUser();
            completed(me, gym, v3, dayThisMonth(1));
            getJson(request(LIST, me).param("scope", "FOLLOWING"));
            completed(me, gym, v5, dayThisMonth(2));

            // when
            String cached = getJson(request(LIST, me).param("scope", "FOLLOWING"));

            // then
            assertThat((Integer) JsonPath.read(cached, "$.data.rows[0].rating.sampleCount")).isEqualTo(1);
            assertThat(redisTemplate.keys("rank:lookback:*")).isNotEmpty();
        }

        private MockHttpServletRequestBuilder crewRequest(long viewer, long crew) throws Exception {
            return request(LIST, viewer).param("scope", "CREW").param("crewId", String.valueOf(crew));
        }
    }

    @Nested
    @DisplayName("조건 구간 목록")
    class Filters {

        @Test
        @DisplayName("설정의 성별·구간 목록을 코드·라벨·경계로 내려 준다")
        void shouldExposeConfiguredBands_whenFiltersRequested() throws Exception {
            // given
            long me = insertUser();

            // when & then
            mockMvc.perform(request(FILTERS, me))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.gender[0].code").value("MALE"))
                    .andExpect(jsonPath("$.data.gender[1].label").value("여자"))
                    .andExpect(jsonPath("$.data.ageBand[0].min").isEmpty())
                    .andExpect(jsonPath("$.data.ageBand[1].code").value("AGE_20S"))
                    .andExpect(jsonPath("$.data.ageBand[1].min").value(20))
                    .andExpect(jsonPath("$.data.ageBand[1].max").value(29))
                    .andExpect(jsonPath("$.data.weightBand.length()").value(5))
                    .andExpect(jsonPath("$.data.heightBand[4].max").isEmpty())
                    .andExpect(jsonPath("$.data.reachBand[1].code").value("REACH_ZERO"))
                    .andExpect(jsonPath("$.data.reachBand[1].min").value(-2));
        }
    }

    @Nested
    @DisplayName("내 점수 상세")
    class Detail {

        @Test
        @DisplayName("레이팅·순위는 목록과 같고 완등 수·최고 난이도·방문 암장 수·기록 목록을 싣는다")
        void shouldMatchListAndSummarizeSamples_whenDetailRequested() throws Exception {
            // given
            long me = insertUser();
            long rival = insertUser();
            follow(me, rival);
            long otherGym = insertGym(true);
            long otherV3 = insertMappedDifficulty(otherGym, "V3", 3, "V3");
            long first = completed(me, gym, v3, dayThisMonth(1));
            long second = completed(me, otherGym, otherV3, dayThisMonth(2));
            long third = completed(me, gym, v5, dayThisMonth(2));
            completedWithoutVideo(me, gym, v5, dayThisMonth(3));
            completed(rival, gym, v5, dayThisMonth(1));
            completed(rival, gym, v5, dayThisMonth(1));
            completed(rival, gym, v5, dayThisMonth(1));
            String list = getJson(request(LIST, me).param("scope", "FOLLOWING"));

            // when
            String firstPage = getJson(request(DETAIL, me).param("scope", "FOLLOWING").param("size", "2"));
            String cursor = JsonPath.read(firstPage, "$.data.nextCursor");
            String secondPage = getJson(request(DETAIL, me).param("scope", "FOLLOWING").param("size", "2")
                    .param("cursor", cursor));

            // then
            assertThat(decimalAt(firstPage, "$.data.rating.value"))
                    .isEqualByComparingTo(decimalAt(list, "$.data.me.rating.value"));
            assertThat(longAt(firstPage, "$.data.rank")).isEqualTo(longAt(list, "$.data.me.rank")).isEqualTo(2);
            assertThat((Integer) JsonPath.read(firstPage, "$.data.completedCount")).isEqualTo(3);
            assertThat((Integer) JsonPath.read(firstPage, "$.data.visitedGymCount")).isEqualTo(2);
            assertThat((String) JsonPath.read(firstPage, "$.data.highestDifficulty.name")).isEqualTo("V5");
            assertThat(longsAt(firstPage, "$.data.records[*].recordId"))
                    .containsExactly(Math.max(second, third), Math.min(second, third));
            assertThat(longsAt(secondPage, "$.data.records[*].recordId")).containsExactly(first);
            assertThat((Boolean) JsonPath.read(secondPage, "$.data.hasNext")).isFalse();
            assertThat((String) JsonPath.read(secondPage, "$.data.records[0].gymName")).isEqualTo(gymNameOf(gym));
            assertThat((String) JsonPath.read(secondPage, "$.data.records[0].difficultyName")).isEqualTo("V3");
            assertThat((Integer) JsonPath.read(secondPage, "$.data.records[0].score")).isEqualTo(scoreValueOf("V3"));
        }

        @Test
        @DisplayName("주 단위 추이는 ISO 월요일 구간으로 빈 주를 0으로 이어 배점 합을 낸다")
        void shouldBucketByIsoWeek_whenUnitIsWeek() throws Exception {
            // given
            long me = insertUser();
            completed(me, gym, v3, LocalDate.parse("2026-08-02"));
            completed(me, gym, v5, LocalDate.parse("2026-08-03"));
            completed(me, gym, v3, LocalDate.parse("2026-08-17"));

            // when
            String body = getJson(request(DETAIL, me).param("unit", "WEEK"));

            // then
            assertThat((List<String>) JsonPath.read(body, "$.data.trend.buckets[*].label"))
                    .containsExactly("2026-07-27", "2026-08-03", "2026-08-10", "2026-08-17");
            assertThat(longsAt(body, "$.data.trend.buckets[*].scoreSum")).containsExactly(
                    (long) scoreValueOf("V3"), (long) scoreValueOf("V5"), 0L, (long) scoreValueOf("V3"));
            assertThat((Boolean) JsonPath.read(body, "$.data.trend.truncated")).isFalse();
            assertThat((String) JsonPath.read(body, "$.data.trend.unit")).isEqualTo("WEEK");
        }

        @Test
        @DisplayName("표본이 없으면 UNRANKED 이고 추이·기록이 비어 있다")
        void shouldReturnEmptyDetail_whenNoSamples() throws Exception {
            // given
            long me = insertUser();

            // when & then
            mockMvc.perform(request(DETAIL, me))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.rank").isEmpty())
                    .andExpect(jsonPath("$.data.excludedReason").value("UNRANKED"))
                    .andExpect(jsonPath("$.data.rating.available").value(false))
                    .andExpect(jsonPath("$.data.completedCount").value(0))
                    .andExpect(jsonPath("$.data.highestDifficulty").isEmpty())
                    .andExpect(jsonPath("$.data.trend.unit").value("MONTH"))
                    .andExpect(jsonPath("$.data.trend.buckets.length()").value(0))
                    .andExpect(jsonPath("$.data.records.length()").value(0))
                    .andExpect(jsonPath("$.data.hasNext").value(false));
        }
    }

    // --- helpers -----------------------------------------------------------------

    private MockHttpServletRequestBuilder request(String path, long viewer) throws Exception {
        return get(path).header("Authorization", bearerToken(viewer));
    }

    private String getJson(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static long longAt(String body, String path) {
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    private static List<Long> longsAt(String body, String path) {
        List<Number> values = JsonPath.read(body, path);
        return values.stream().map(Number::longValue).toList();
    }

    private static BigDecimal decimalAt(String body, String path) {
        return new BigDecimal(JsonPath.read(body, path).toString());
    }

    /** USER-003 ⑱ⓐ 산식을 테스트 안에서 따로 적는다: {@code [Σ + 2000 × (1 − 0.99^n)] ÷ 20}, 소수 첫째 자리 HALF_UP. */
    private static BigDecimal expectedRating(long scoreSum, int sampleCount) {
        BigDecimal volume = BigDecimal.valueOf(2000)
                .multiply(BigDecimal.ONE.subtract(BigDecimal.valueOf(Math.pow(0.99, sampleCount))));
        return BigDecimal.valueOf(scoreSum).add(volume).divide(BigDecimal.valueOf(20), 1, RoundingMode.HALF_UP);
    }
}
