package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

@DisplayName("세그먼트 보드 Champion 통합 테스트")
class ChampionBoardIntegrationTest extends SegmentBoardTestSupport {

    private long gym;
    private long easy;
    private long middle;
    private long hard;
    private long inactive;
    private long pending;
    private long untouched;

    @BeforeEach
    void setUpDifficulties() {
        gym = insertGym(true);
        easy = insertUnmappedDifficulty(gym, "노랑", 1);
        middle = insertUnmappedDifficulty(gym, "초록", 2);
        hard = insertColorDifficulty(gym, "#0000FF", 3, CONFIRMED, null);
        inactive = insertDifficulty(gym, "옛 체계", 4, INACTIVE, null);
        pending = insertDifficulty(gym, "검수 대기", 6, PENDING_REVIEW, null);
        untouched = insertUnmappedDifficulty(gym, "검정", 5);
    }

    @Test
    @DisplayName("칩은 기간 내 완등이 있는 확정된 난이도만 쉬운 순으로 내리고 기본 난이도는 내가 완등한 가장 어려운 칩이다")
    void shouldSelectMyHardestChip_whenGymDifficultyIdOmitted() throws Exception {
        // given
        long me = insertUser();
        long other = insertUser();
        completed(me, gym, easy, dayThisMonth(1));
        completed(me, gym, middle, dayThisMonth(3));
        completed(me, gym, middle, dayThisMonth(7));
        failed(me, gym, middle, dayThisMonth(9));
        completed(me, gym, inactive, dayThisMonth(9));
        completed(me, gym, pending, dayThisMonth(9));
        completedWithoutVideo(me, gym, hard, dayThisMonth(9));
        completed(other, gym, hard, dayThisMonth(2));
        failed(other, gym, untouched, dayThisMonth(2));

        // when & then
        champion(me, gym, "MONTH", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.difficulties.length()").value(3))
                .andExpect(jsonPath("$.data.difficulties[0].gymDifficultyId").value(easy))
                .andExpect(jsonPath("$.data.difficulties[1].gymDifficultyId").value(middle))
                .andExpect(jsonPath("$.data.difficulties[2].gymDifficultyId").value(hard))
                .andExpect(jsonPath("$.data.difficulties[2].type").value("COLOR"))
                .andExpect(jsonPath("$.data.difficulties[2].hexCode").value("#0000FF"))
                .andExpect(jsonPath("$.data.difficulties[2].name").doesNotExist())
                .andExpect(jsonPath("$.data.difficulties[0].name").value("노랑"))
                .andExpect(jsonPath("$.data.selected.gymDifficultyId").value(middle))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].userId").value(me))
                .andExpect(jsonPath("$.data.rows[0].completedCount").value(2))
                .andExpect(jsonPath("$.data.rows[0].lastClimbDate").value(dayThisMonth(7).toString()))
                .andExpect(jsonPath("$.data.me.completedCount").value(2));
    }

    @Test
    @DisplayName("기간 내 완등이 없는 사용자의 기본 난이도는 가장 쉬운 칩이다")
    void shouldSelectEasiestChip_whenViewerHasNoCompletion() throws Exception {
        // given
        long viewer = insertUser();
        long other = insertUser();
        completed(other, gym, middle, dayThisMonth(1));
        completed(other, gym, hard, dayThisMonth(1));

        // when & then
        champion(viewer, gym, "MONTH", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.selected.gymDifficultyId").value(middle))
                .andExpect(jsonPath("$.data.rows[0].userId").value(other))
                .andExpect(jsonPath("$.data.me").doesNotExist());
    }

    @Test
    @DisplayName("완등 수가 같으면 동순위이고 다음 순위는 건너뛰며 탈퇴자는 빠진다")
    void shouldAssignCompetitionRanksAndDropWithdrawn_whenCountsTie() throws Exception {
        // given
        long first = insertUser();
        long tiedA = insertUser();
        long tiedB = insertUser();
        long fourth = insertUser();
        long withdrawn = insertUser();
        seedCompletions(first, easy, 3);
        seedCompletions(tiedA, easy, 2);
        seedCompletions(tiedB, easy, 2);
        seedCompletions(fourth, easy, 1);
        seedCompletions(withdrawn, easy, 9);
        withdraw(withdrawn);

        // when & then
        champion(fourth, gym, "MONTH", easy)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.rows[0].userId").value(first))
                .andExpect(jsonPath("$.data.rows[0].rank").value(1))
                .andExpect(jsonPath("$.data.rows[1].userId").value(Math.min(tiedA, tiedB)))
                .andExpect(jsonPath("$.data.rows[1].rank").value(2))
                .andExpect(jsonPath("$.data.rows[2].userId").value(Math.max(tiedA, tiedB)))
                .andExpect(jsonPath("$.data.rows[2].rank").value(2))
                .andExpect(jsonPath("$.data.rows[3].userId").value(fourth))
                .andExpect(jsonPath("$.data.rows[3].rank").value(4))
                .andExpect(jsonPath("$.data.me.rank").value(4));
    }

    @Test
    @DisplayName("이 암장의 완등 0건 난이도는 빈 목록으로 열고 검수 대기·비활성·다른 암장 난이도는 400 이다")
    void shouldOpenEmptyBoardOrReject_whenRequestedDifficultyVaries() throws Exception {
        // given
        long me = insertUser();
        completed(me, gym, easy, dayThisMonth(1));
        long otherGym = insertGym(true);
        long foreign = insertUnmappedDifficulty(otherGym, "남의 난이도", 1);

        // when & then
        champion(me, gym, "MONTH", untouched)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.selected.gymDifficultyId").value(untouched))
                .andExpect(jsonPath("$.data.rows.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.me").doesNotExist());
        champion(me, gym, "MONTH", inactive)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
        champion(me, gym, "MONTH", pending)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
        champion(me, gym, "MONTH", foreign)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANK_INVALID_FILTER"));
    }

    @Test
    @DisplayName("칩이 하나도 없으면 선택 난이도 없이 빈 목록이다")
    void shouldReturnEmptyBoard_whenNoChipExists() throws Exception {
        // given
        long me = insertUser();
        completed(me, gym, easy, dayLastMonth(10));

        // when & then
        champion(me, gym, "MONTH", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.difficulties.length()").value(0))
                .andExpect(jsonPath("$.data.selected").doesNotExist())
                .andExpect(jsonPath("$.data.rows.length()").value(0))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    @DisplayName("동순위가 페이지 경계를 걸쳐도 커서를 따라가면 전체 순위를 순서대로 받고 순위 번호는 전체 기준이다")
    void shouldKeepGlobalRanksAcrossPages_whenTieSpansPageBoundary() throws Exception {
        // given
        List<Long> users = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            users.add(insertUser());
        }
        int[] counts = {3, 2, 2, 2, 1};
        for (int index = 0; index < counts.length; index++) {
            seedCompletions(users.get(index), easy, counts[index]);
        }

        // when
        List<Long> walked = new ArrayList<>();
        List<Integer> ranks = new ArrayList<>();
        String cursor = null;
        do {
            MockHttpServletRequestBuilder request = get("/api/v1/ranks/segments/{gymId}/champion", gym)
                    .header("Authorization", bearerToken(users.getFirst()))
                    .param("gymDifficultyId", String.valueOf(easy))
                    .param("size", "2");
            if (cursor != null) {
                request.param("cursor", cursor);
            }
            String body = mockMvc.perform(request).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString();
            List<Number> userIds = JsonPath.read(body, "$.data.rows[*].userId");
            userIds.forEach(userId -> walked.add(userId.longValue()));
            ranks.addAll(JsonPath.read(body, "$.data.rows[*].rank"));
            cursor = JsonPath.read(body, "$.data.nextCursor");
        } while (cursor != null);

        // then
        assertThat(walked).containsExactlyElementsOf(users);
        assertThat(ranks).containsExactly(1, 2, 2, 2, 5);
    }

    @Test
    @DisplayName("숫자가 아닌 난이도 ID 는 500 이 아니라 BAD_REQUEST 400 이다")
    void shouldRespondBadRequest_whenGymDifficultyIdIsNotNumeric() throws Exception {
        // given
        long me = insertUser();

        // when & then
        mockMvc.perform(get("/api/v1/ranks/segments/{gymId}/champion", gym)
                        .header("Authorization", bearerToken(me))
                        .param("gymDifficultyId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("차단 관계인 Champion 행은 순위·완등 수를 두고 닉네임·프로필만 가린다")
    void shouldMaskIdentityButKeepCount_whenChampionRowIsBlocked() throws Exception {
        // given
        long me = insertUser();
        long blockedByMe = insertUser();
        seedCompletions(blockedByMe, easy, 3);
        seedCompletions(me, easy, 1);
        block(me, blockedByMe);

        // when & then
        champion(me, gym, "MONTH", easy)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows[0].userId").value(blockedByMe))
                .andExpect(jsonPath("$.data.rows[0].rank").value(1))
                .andExpect(jsonPath("$.data.rows[0].blocked").value(true))
                .andExpect(jsonPath("$.data.rows[0].nickname").doesNotExist())
                .andExpect(jsonPath("$.data.rows[0].profileUrl").doesNotExist())
                .andExpect(jsonPath("$.data.rows[0].completedCount").value(3))
                .andExpect(jsonPath("$.data.me.blocked").value(false));
    }

    private void seedCompletions(long userId, long gymDifficultyId, int count) {
        for (int index = 0; index < count; index++) {
            completed(userId, gym, gymDifficultyId, dayThisMonth(1 + index));
        }
    }
}
