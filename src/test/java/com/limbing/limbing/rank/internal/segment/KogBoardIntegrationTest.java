package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("세그먼트 보드 KOG 통합 테스트")
class KogBoardIntegrationTest extends SegmentBoardTestSupport {

    @Test
    @DisplayName("KOG 레이팅은 암장·기간 창의 매핑된 영상 완등 전부로 계산하고 미매핑·영상 없는 기록은 뺀다")
    void shouldRateWithMappedVideoCompletions_whenGymHasMixedRecords() throws Exception {
        // given
        long me = insertUser();
        long gym = insertGym(true);
        long v3 = insertMappedDifficulty(gym, "V3", 1, "V3");
        long v5 = insertMappedDifficulty(gym, "V5", 2, "V5");
        long unmapped = insertUnmappedDifficulty(gym, "미매핑", 3);
        completed(me, gym, v3, dayThisMonth(1));
        completed(me, gym, v3, dayThisMonth(2));
        completed(me, gym, v5, dayThisMonth(3));
        completed(me, gym, unmapped, dayThisMonth(4));
        completed(me, gym, null, dayThisMonth(4));
        completedWithoutVideo(me, gym, v5, dayThisMonth(5));
        failed(me, gym, v5, dayThisMonth(6));
        long expectedSum = 2L * scoreValueOf("V3") + scoreValueOf("V5");

        // when & then
        board(me, gym, "kog", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].userId").value(me))
                .andExpect(jsonPath("$.data.rows[0].rank").value(1))
                .andExpect(jsonPath("$.data.rows[0].rating.value").value(handRating(expectedSum, 3).doubleValue()))
                .andExpect(jsonPath("$.data.rows[0].rating.sampleCount").value(3))
                .andExpect(jsonPath("$.data.rows[0].completedCount").value(5))
                .andExpect(jsonPath("$.data.rows[0].highestDifficulty.name").value("V5"))
                .andExpect(jsonPath("$.data.rows[0].highestDifficulty.standardDifficultyId")
                        .value(standardDifficultyId("V5")))
                .andExpect(jsonPath("$.data.rows[0].tier").doesNotExist())
                .andExpect(jsonPath("$.data.me.userId").value(me));
    }

    @Test
    @DisplayName("레이팅이 같으면 동순위이고 다음 순위는 건너뛴다")
    void shouldAssignCompetitionRanks_whenRatingsTie() throws Exception {
        // given
        long gym = insertGym(true);
        long v2 = insertMappedDifficulty(gym, "V2", 1, "V2");
        long v6 = insertMappedDifficulty(gym, "V6", 2, "V6");
        long top = insertUser();
        long tiedA = insertUser();
        long tiedB = insertUser();
        long last = insertUser();
        completed(top, gym, v6, dayThisMonth(1));
        completed(top, gym, v6, dayThisMonth(2));
        completed(tiedB, gym, v6, dayThisMonth(1));
        completed(tiedA, gym, v6, dayThisMonth(3));
        completed(last, gym, v2, dayThisMonth(1));

        // when & then
        board(last, gym, "kog", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].userId").value(top))
                .andExpect(jsonPath("$.data.rows[0].rank").value(1))
                .andExpect(jsonPath("$.data.rows[1].userId").value(Math.min(tiedA, tiedB)))
                .andExpect(jsonPath("$.data.rows[1].rank").value(2))
                .andExpect(jsonPath("$.data.rows[2].userId").value(Math.max(tiedA, tiedB)))
                .andExpect(jsonPath("$.data.rows[2].rank").value(2))
                .andExpect(jsonPath("$.data.rows[3].userId").value(last))
                .andExpect(jsonPath("$.data.rows[3].rank").value(4))
                .andExpect(jsonPath("$.data.me.rank").value(4));
    }

    @Test
    @DisplayName("비활성 암장은 기록이 있어도 없는 암장과 같이 404 다")
    void shouldRejectInactiveAndMissingGym_whenRequested() throws Exception {
        // given: 단말에 남은 옛 선택은 404 를 받고 암장 검색에서 다시 고른다
        long me = insertUser();
        long inactiveGym = insertGym(false);
        long v3 = insertMappedDifficulty(inactiveGym, "V3", 1, "V3");
        completed(me, inactiveGym, v3, dayThisMonth(1));

        // when & then
        board(me, inactiveGym, "kog", "MONTH", null, 20)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RANK_GYM_NOT_FOUND"));
        board(me, Long.MAX_VALUE, "kog", "MONTH", null, 20)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RANK_GYM_NOT_FOUND"));
    }

    @Test
    @DisplayName("통합 난이도 미매핑 암장의 KOG 상세는 RANK_GYM_UNMAPPED 400 이다")
    void shouldRejectKogDetail_whenGymIsUnmapped() throws Exception {
        // given
        long me = insertUser();
        long gym = insertGym(true);
        long unmapped = insertUnmappedDifficulty(gym, "빨강", 1);
        completed(me, gym, unmapped, dayThisMonth(1));

        // when & then
        board(me, gym, "kog", "MONTH", null, 20)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_GYM_UNMAPPED"));
    }

    @Test
    @DisplayName("월간 KOG 는 지난달 기록을 세지 않는다")
    void shouldExcludeLastMonth_whenPeriodIsMonth() throws Exception {
        // given
        long me = insertUser();
        long gym = insertGym(true);
        long v4 = insertMappedDifficulty(gym, "V4", 1, "V4");
        completed(me, gym, v4, dayThisMonth(1));
        completed(me, gym, v4, dayLastMonth(15));

        // when & then
        board(me, gym, "kog", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].rating.sampleCount").value(1));
    }

    @Test
    @DisplayName("연간 KOG 는 올해 1월 1일 기록을 세고 작년 12월 31일 기록은 세지 않는다")
    void shouldCountFromJanuaryFirst_whenPeriodIsYear() throws Exception {
        // given
        long me = insertUser();
        long gym = insertGym(true);
        long v4 = insertMappedDifficulty(gym, "V4", 1, "V4");
        int year = today().getYear();
        completed(me, gym, v4, LocalDate.of(year, 1, 1));
        completed(me, gym, v4, today());
        completed(me, gym, v4, LocalDate.of(year - 1, 12, 31));

        // when & then
        board(me, gym, "kog", "YEAR", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].rating.sampleCount").value(2));
    }

    @Test
    @DisplayName("일부만 매핑된 암장에서 완등 수는 영상 완등 전부를 세고 표본 수는 매핑된 완등만 센다")
    void shouldCountAllVideoCompletionsButSampleOnlyMapped_whenGymIsPartiallyMapped() throws Exception {
        // given
        long me = insertUser();
        long onlyUnmapped = insertUser();
        long gym = insertGym(true);
        long v3 = insertMappedDifficulty(gym, "V3", 1, "V3");
        long unmapped = insertUnmappedDifficulty(gym, "미매핑", 2);
        completed(me, gym, v3, dayThisMonth(1));
        completed(me, gym, v3, dayThisMonth(2));
        completed(me, gym, unmapped, dayThisMonth(3));
        completed(me, gym, null, dayThisMonth(4));
        completedWithoutVideo(me, gym, unmapped, dayThisMonth(5));
        completed(onlyUnmapped, gym, unmapped, dayThisMonth(1));

        // when & then
        board(me, gym, "kog", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].userId").value(me))
                .andExpect(jsonPath("$.data.rows[0].rating.sampleCount").value(2))
                .andExpect(jsonPath("$.data.rows[0].completedCount").value(4));
    }

    @Test
    @DisplayName("V3 두 번과 V5 한 번 완등의 KOG 레이팅은 손으로 계산한 83.7 이다")
    void shouldMatchHandComputedLiteral_whenTwoV3AndOneV5() throws Exception {
        // given
        // (450 × 2 + 715 + 2000 × (1 − 0.99³)) ÷ 20 = (1615 + 59.402) ÷ 20 = 83.7201 → 83.7
        long me = insertUser();
        long gym = insertGym(true);
        long v3 = insertMappedDifficulty(gym, "V3", 1, "V3");
        long v5 = insertMappedDifficulty(gym, "V5", 2, "V5");
        completed(me, gym, v3, dayThisMonth(1));
        completed(me, gym, v3, dayThisMonth(2));
        completed(me, gym, v5, dayThisMonth(3));

        // when & then
        assertThat(scoreValueOf("V3")).isEqualTo(450);
        assertThat(scoreValueOf("V5")).isEqualTo(715);
        board(me, gym, "kog", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].rating.value").value(83.7));
    }

    @Test
    @DisplayName("차단 관계인 KOG 행은 순위·레이팅을 두고 닉네임·프로필만 가린다")
    void shouldMaskIdentityButKeepRank_whenKogRowIsBlocked() throws Exception {
        // given
        long me = insertUser();
        long blocked = insertUser();
        long gym = insertGym(true);
        long v5 = insertMappedDifficulty(gym, "V5", 1, "V5");
        completed(blocked, gym, v5, dayThisMonth(1));
        completed(blocked, gym, v5, dayThisMonth(2));
        completed(me, gym, v5, dayThisMonth(1));
        block(blocked, me);

        // when & then
        board(me, gym, "kog", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].userId").value(blocked))
                .andExpect(jsonPath("$.data.rows[0].rank").value(1))
                .andExpect(jsonPath("$.data.rows[0].blocked").value(true))
                .andExpect(jsonPath("$.data.rows[0].nickname").doesNotExist())
                .andExpect(jsonPath("$.data.rows[0].profileUrl").doesNotExist())
                .andExpect(jsonPath("$.data.rows[0].rating.sampleCount").value(2))
                .andExpect(jsonPath("$.data.rows[1].blocked").value(false))
                .andExpect(jsonPath("$.data.rows[1].nickname").value(nicknameOf(me)));
    }

    /** {@code RatingFormula} 를 거치지 않고 명세 산식 {@code [Σ + 2000 × (1 − 0.99^n)] ÷ 20} 을 직접 계산한다. */
    private static BigDecimal handRating(long scoreSum, int sampleCount) {
        BigDecimal volume = BigDecimal.valueOf(2000).multiply(
                BigDecimal.ONE.subtract(BigDecimal.valueOf(Math.pow(0.99, sampleCount))));
        return BigDecimal.valueOf(scoreSum).add(volume).divide(BigDecimal.valueOf(20), 1, RoundingMode.HALF_UP);
    }
}
