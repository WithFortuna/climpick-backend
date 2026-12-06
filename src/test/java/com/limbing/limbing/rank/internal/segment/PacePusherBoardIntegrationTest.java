package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.limbing.limbing.rank.internal.util.PacePusherScoreTable;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

@DisplayName("세그먼트 보드 Pace Pusher 통합 테스트")
class PacePusherBoardIntegrationTest extends SegmentBoardTestSupport {

    @Autowired
    private PacePusherScoreTable pacePusherScoreTable;

    @Test
    @DisplayName("방문 일수는 영상 있는 기록의 고유 등반일 수이고 실패도 방문이며 영상 없는 기록은 세지 않는다")
    void shouldCountDistinctVideoDays_whenRecordsShareDateOrLackVideo() throws Exception {
        // given
        long me = insertUser();
        long gym = insertGym(true);
        long difficulty = insertUnmappedDifficulty(gym, "빨강", 1);
        completed(me, gym, difficulty, dayThisMonth(1));
        completed(me, gym, null, dayThisMonth(1));
        failed(me, gym, difficulty, dayThisMonth(2));
        completedWithoutVideo(me, gym, difficulty, dayThisMonth(3));
        failedWithoutVideo(me, gym, difficulty, dayThisMonth(4));

        // when & then
        board(me, gym, "pace-pusher", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].visitDays").value(2))
                .andExpect(jsonPath("$.data.rows[0].completedCount").value(2))
                .andExpect(jsonPath("$.data.rows[0].score")
                        .value(pacePusherScoreTable.score(SegmentPeriod.MONTH, 2, 2).doubleValue()))
                .andExpect(jsonPath("$.data.me.userId").value(me));
    }

    @Test
    @DisplayName("월간 12일 방문은 방문 항 120.0 이고 완등마다 10점이 더해진다")
    void shouldScoreVisitCurvePlusTenPerCompletion_whenTwelveVisitDays() throws Exception {
        // given
        long me = insertUser();
        long gym = insertGym(true);
        for (int day = 1; day <= 12; day++) {
            failed(me, gym, null, dayThisMonth(day));
        }
        completed(me, gym, null, dayThisMonth(1));
        completed(me, gym, null, dayThisMonth(2));
        completed(me, gym, null, dayThisMonth(2));

        // when & then
        assertThat(pacePusherScoreTable.visitScore(SegmentPeriod.MONTH, 12)).isEqualByComparingTo("120.0");
        board(me, gym, "pace-pusher", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].visitDays").value(12))
                .andExpect(jsonPath("$.data.rows[0].completedCount").value(3))
                .andExpect(jsonPath("$.data.rows[0].score").value(new BigDecimal("150.0").doubleValue()));
    }

    @Test
    @DisplayName("탈퇴자는 빠지고 차단 관계 행은 순위·점수를 두고 신원만 가린다")
    void shouldExcludeWithdrawnAndMaskBlocked_whenPopulationHasBoth() throws Exception {
        // given
        long me = insertUser();
        long blockedByMe = insertUser();
        long blockingMe = insertUser();
        long withdrawn = insertUser();
        long gym = insertGym(true);
        for (int day = 1; day <= 5; day++) {
            completed(withdrawn, gym, null, dayThisMonth(day));
        }
        completed(blockedByMe, gym, null, dayThisMonth(1));
        completed(blockedByMe, gym, null, dayThisMonth(2));
        completed(blockingMe, gym, null, dayThisMonth(1));
        failed(me, gym, null, dayThisMonth(1));
        block(me, blockedByMe);
        block(blockingMe, me);
        withdraw(withdrawn);

        // when & then
        board(me, gym, "pace-pusher", "MONTH", null, 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.rows[0].userId").value(blockedByMe))
                .andExpect(jsonPath("$.data.rows[0].rank").value(1))
                .andExpect(jsonPath("$.data.rows[0].blocked").value(true))
                .andExpect(jsonPath("$.data.rows[0].nickname").doesNotExist())
                .andExpect(jsonPath("$.data.rows[0].profileUrl").doesNotExist())
                .andExpect(jsonPath("$.data.rows[0].score")
                        .value(pacePusherScoreTable.score(SegmentPeriod.MONTH, 2, 2).doubleValue()))
                .andExpect(jsonPath("$.data.rows[1].userId").value(blockingMe))
                .andExpect(jsonPath("$.data.rows[1].blocked").value(true))
                .andExpect(jsonPath("$.data.rows[2].userId").value(me))
                .andExpect(jsonPath("$.data.rows[2].rank").value(3))
                .andExpect(jsonPath("$.data.rows[2].blocked").value(false))
                .andExpect(jsonPath("$.data.rows[2].nickname").value(nicknameOf(me)))
                .andExpect(jsonPath("$.data.me.rank").value(3));
    }

    @Test
    @DisplayName("커서를 따라가면 전체 순위를 빠짐없이 겹치지 않게 순서대로 받는다")
    void shouldWalkWholeRankingWithoutGapsOrDuplicates_whenFollowingCursor() throws Exception {
        // given
        long gym = insertGym(true);
        List<Long> expectedOrder = new ArrayList<>();
        for (int completions = 5; completions >= 1; completions--) {
            long user = insertUser();
            for (int count = 0; count < completions; count++) {
                completed(user, gym, null, dayThisMonth(1));
            }
            expectedOrder.add(user);
        }
        long viewer = expectedOrder.getLast();

        // when
        List<Long> walked = new ArrayList<>();
        List<Boolean> hasNextFlags = new ArrayList<>();
        String cursor = null;
        do {
            MvcResult result = board(viewer, gym, "pace-pusher", "MONTH", cursor, 2)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(5))
                    .andExpect(jsonPath("$.data.me.userId").value(viewer))
                    .andReturn();
            String body = result.getResponse().getContentAsString();
            List<Number> userIds = JsonPath.read(body, "$.data.rows[*].userId");
            userIds.forEach(userId -> walked.add(userId.longValue()));
            boolean hasNext = JsonPath.read(body, "$.data.hasNext");
            hasNextFlags.add(hasNext);
            cursor = JsonPath.read(body, "$.data.nextCursor");
        } while (cursor != null);

        // then
        assertThat(walked).containsExactlyElementsOf(expectedOrder);
        assertThat(hasNextFlags).containsExactly(true, true, false);
    }

    @Test
    @DisplayName("비활성 암장과 없는 암장은 404, 알 수 없는 기간은 400 이다")
    void shouldRejectInactiveOrMissingGymAndUnknownPeriod_whenRequested() throws Exception {
        // given
        long me = insertUser();
        long inactiveGym = insertGym(false);
        long activeGym = insertGym(true);
        completed(me, inactiveGym, null, dayThisMonth(1));

        // when & then
        board(me, inactiveGym, "pace-pusher", "MONTH", null, 20)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RANK_GYM_NOT_FOUND"));
        summary(me, inactiveGym, "MONTH")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RANK_GYM_NOT_FOUND"));
        board(me, Long.MAX_VALUE, "pace-pusher", "MONTH", null, 20)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RANK_GYM_NOT_FOUND"));
        board(me, activeGym, "pace-pusher", "WEEK", null, 20)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
    }
}
