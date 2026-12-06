package com.limbing.limbing.notification.internal.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.limbing.limbing.crew.CrewApi;
import com.limbing.limbing.crew.CrewResponse;
import com.limbing.limbing.notification.internal.application.dto.NotificationText;
import com.limbing.limbing.notification.internal.application.dto.PushMessage;
import com.limbing.limbing.notification.internal.application.service.message.NotificationMessageCatalog;
import com.limbing.limbing.notification.internal.application.service.message.NotificationMessageVariables;
import com.limbing.limbing.notification.internal.application.service.message.NotificationMessageVariablesFixtures;
import com.limbing.limbing.notification.internal.domain.Notification;
import com.limbing.limbing.notification.internal.domain.NotificationType;
import com.limbing.limbing.translation.SupportedLanguage;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserResponse;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("NotificationMessageRenderer 단위 테스트")
class NotificationMessageRendererTest {

    private static final Long RECIPIENT_ID = 1L;
    private static final Long ACTOR_ID = 2L;
    private static final Long CREW_ID = 5L;
    private static final Instant CREATED_AT = Instant.parse("2026-09-23T00:00:00Z");

    @Mock
    private UserApi userApi;
    @Mock
    private CrewApi crewApi;
    /** 언어 조회 전용. 행위자 조회 여부를 보는 단언이 언어 조회에 섞이지 않게 따로 둔다. */
    @Mock
    private UserApi languageUserApi;

    private NotificationMessageRenderer renderer;

    @BeforeEach
    void setUp() {
        renderer = new NotificationMessageRenderer(new NotificationMessageCatalog(),
                NotificationMessageVariablesFixtures.all(), new NotificationLanguageResolver(languageUserApi), userApi, crewApi);
    }

    @Test
    @DisplayName("영상 좋아요는 행위자 닉네임을 담은 문구와 record 참조 data 로 렌더링한다")
    void shouldRenderRecordLiked_withActorNicknameAndRecordData() {
        // given
        stubActor("용감한 판다");
        Notification notification = notification(NotificationType.RECORD_LIKED, 10L, null, null);

        // when
        PushMessage message = renderer.render(notification);

        // then
        assertThat(message.title()).isEqualTo("새 좋아요");
        assertThat(message.body()).isEqualTo("용감한 판다님이 회원님의 영상을 좋아합니다.");
        assertThat(message.data()).containsOnly(
                entry("type", "RECORD_LIKED"),
                entry("notificationId", "100"),
                entry("recordId", "10"));
        then(crewApi).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("답글은 record·comment 참조를 모두 data 에 싣는다")
    void shouldRenderReplyCreated_withRecordAndCommentData() {
        // given
        stubActor("판다");
        Notification notification = notification(NotificationType.REPLY_CREATED, 10L, 77L, null);

        // when
        PushMessage message = renderer.render(notification);

        // then
        assertThat(message.title()).isEqualTo("새 답글");
        assertThat(message.body()).isEqualTo("판다님이 회원님의 댓글에 답글을 남겼습니다.");
        assertThat(message.data()).containsEntry("recordId", "10").containsEntry("commentId", "77")
                .doesNotContainKey("crewId");
    }

    @Test
    @DisplayName("팔로우는 참조 ID 가 없으므로 data 에 type 과 notificationId 만 남는다")
    void shouldRenderUserFollowed_withoutReferenceIds() {
        // given
        stubActor("판다");
        Notification notification = notification(NotificationType.USER_FOLLOWED, null, null, null);

        // when
        PushMessage message = renderer.render(notification);

        // then
        assertThat(message.title()).isEqualTo("새 팔로워");
        assertThat(message.body()).isEqualTo("판다님이 회원님을 팔로우하기 시작했습니다.");
        assertThat(message.data()).containsOnlyKeys("type", "notificationId");
    }

    @Test
    @DisplayName("크루 가입 신청은 행위자 닉네임과 크루명을 함께 담고 crewId 를 data 에 싣는다")
    void shouldRenderCrewJoinRequested_withActorAndCrewName() {
        // given
        stubActor("신청자");
        stubCrew("초보 모임");
        Notification notification = notification(NotificationType.CREW_JOIN_REQUESTED, null, null, CREW_ID);

        // when
        PushMessage message = renderer.render(notification);

        // then
        assertThat(message.title()).isEqualTo("크루 가입 신청");
        assertThat(message.body()).isEqualTo("신청자님이 초보 모임 크루에 가입을 신청했습니다.");
        assertThat(message.data()).containsEntry("crewId", "5").doesNotContainKeys("recordId", "commentId");
    }

    @Test
    @DisplayName("승인·거절·강퇴는 크루명만 쓰고 행위자(리더)를 조회하지 않는다")
    void shouldRenderCrewDecisions_withCrewNameOnly() {
        // given
        stubCrew("초보 모임");

        // when
        PushMessage approved = renderer.render(notification(NotificationType.CREW_APPLICATION_APPROVED, null, null, CREW_ID));
        PushMessage rejected = renderer.render(notification(NotificationType.CREW_APPLICATION_REJECTED, null, null, CREW_ID));
        PushMessage expelled = renderer.render(notification(NotificationType.CREW_MEMBER_EXPELLED, null, null, CREW_ID));

        // then
        assertThat(approved.body()).isEqualTo("초보 모임 크루 가입이 승인되었습니다.");
        assertThat(rejected.body()).isEqualTo("초보 모임 크루 가입이 거절되었습니다.");
        assertThat(expelled.body()).isEqualTo("초보 모임 크루에서 내보내졌습니다.");
        then(userApi).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("행위자가 익명화되었거나 조회되지 않으면 대체 표기를 쓰고, 크루가 없어도 대체 표기를 쓴다")
    void shouldFallbackToPlaceholders_whenActorOrCrewMissing() {
        // given
        given(userApi.getUsersByIds(List.of(ACTOR_ID))).willReturn(List.of());
        given(crewApi.findByIdOptional(CREW_ID)).willReturn(Optional.empty());
        Notification anonymized = Notification.of(100L, RECIPIENT_ID, null, NotificationType.RECORD_LIKED,
                10L, null, null, null, "k", false, CREATED_AT);

        // when
        PushMessage anonymizedMessage = renderer.render(anonymized);
        PushMessage unknownActor = renderer.render(notification(NotificationType.COMMENT_CREATED, 10L, 77L, null));
        PushMessage unknownCrew = renderer.render(notification(NotificationType.CREW_APPLICATION_APPROVED, null, null, CREW_ID));

        // then
        assertThat(anonymizedMessage.body()).startsWith("알 수 없는 사용자");
        assertThat(unknownActor.body()).startsWith("알 수 없는 사용자");
        assertThat(unknownCrew.body()).startsWith("알 수 없는 크루");
    }

    @Test
    @DisplayName("티어 승급은 한국어 티어명과 로마 숫자 디비전으로 렌더링하고 payload 를 data 에 싣는다")
    void shouldRenderTierPromoted_withTierNameAndRomanDivision() {
        // given
        Notification notification = achievement(NotificationType.TIER_PROMOTED, null,
                Map.of("tier", "SILVER", "division", "3", "ratingScore", "200.0"));

        // when
        PushMessage message = renderer.render(notification);

        // then
        assertThat(message.title()).isEqualTo("티어 승급");
        assertThat(message.body()).isEqualTo("실버 III 티어로 승급했습니다!");
        assertThat(message.data()).containsOnly(
                entry("type", "TIER_PROMOTED"),
                entry("notificationId", "100"),
                entry("tier", "SILVER"),
                entry("division", "3"),
                entry("ratingScore", "200.0"));
        then(userApi).shouldHaveNoInteractions();
        then(crewApi).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("단일 디비전 티어(MASTER)는 디비전 없이 티어명만 쓴다")
    void shouldRenderTierWithoutDivision_whenDivisionMissing() {
        // when
        PushMessage message = renderer.render(achievement(NotificationType.TIER_PROMOTED, null,
                Map.of("tier", "MASTER", "ratingScore", "11000.0")));

        // then
        assertThat(message.body()).isEqualTo("마스터 티어로 승급했습니다!");
    }

    @Test
    @DisplayName("리더보드 구간 진입은 구간과 현재 순위를, 1위 구간은 1위 달성 문구를 쓴다")
    void shouldRenderLeaderboardBandEntered_withBandAndRank() {
        // when
        PushMessage top10 = renderer.render(achievement(NotificationType.LEADERBOARD_BAND_ENTERED, null,
                Map.of("band", "10", "rank", "7")));
        PushMessage first = renderer.render(achievement(NotificationType.LEADERBOARD_BAND_ENTERED, null,
                Map.of("band", "1", "rank", "1")));

        // then
        assertThat(top10.title()).isEqualTo("리더보드 진입");
        assertThat(top10.body()).isEqualTo("전체 리더보드 TOP 10에 진입했습니다! 현재 7위.");
        assertThat(top10.data()).containsEntry("band", "10").containsEntry("rank", "7");
        assertThat(first.body()).isEqualTo("전체 리더보드 1위에 올랐습니다!");
    }

    @Test
    @DisplayName("세그먼트 TOP3 진입은 암장명·기간 유형(월간·연간)·보드명과 현재 순위로 렌더링한다")
    void shouldRenderSegmentTop3Entered_withGymPeriodTypeBoardAndRank() {
        // when
        PushMessage monthly = renderer.render(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null, Map.of(
                "gymId", "12", "gymName", "더클라임 강남", "board", "PACE_PUSHER",
                "periodType", "MONTH", "periodKey", "2026-03", "rank", "2")));
        PushMessage yearly = renderer.render(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null, Map.of(
                "gymId", "12", "gymName", "더클라임 강남", "board", "CHAMPION",
                "periodType", "YEAR", "periodKey", "2026", "gymDifficultyId", "40", "rank", "1")));

        // then
        assertThat(monthly.title()).isEqualTo("세그먼트 TOP 3");
        assertThat(monthly.body()).isEqualTo("더클라임 강남 월간 Pace Pusher 보드 TOP 3에 진입했습니다! 현재 2위.");
        assertThat(monthly.data()).containsEntry("gymId", "12").containsEntry("board", "PACE_PUSHER")
                .containsEntry("periodType", "MONTH").containsEntry("periodKey", "2026-03");
        assertThat(yearly.body()).isEqualTo("더클라임 강남 연간 Champion 보드 TOP 3에 진입했습니다! 현재 1위.");
        assertThat(yearly.data()).containsEntry("gymDifficultyId", "40");
    }

    @Test
    @DisplayName("Champion 은 색 난이도를 그 언어의 색 이름으로, 라벨 난이도를 그대로 괄호 안에 쓴다")
    void shouldRenderChampionDifficulty_inParentheses() {
        // when
        PushMessage color = renderer.render(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null, champion(
                "COLOR", "RED")));
        PushMessage label = renderer.render(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null, champion(
                "LABEL", "V5")));
        PushMessage unknownColor = renderer.render(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null, champion(
                "COLOR", "TEAL")));

        // then
        assertThat(color.body()).isEqualTo("더클라임 강남 월간 Champion(빨강) 보드 TOP 3에 진입했습니다! 현재 3위.");
        assertThat(label.body()).isEqualTo("더클라임 강남 월간 Champion(V5) 보드 TOP 3에 진입했습니다! 현재 3위.");
        assertThat(unknownColor.body()).isEqualTo("더클라임 강남 월간 Champion(TEAL) 보드 TOP 3에 진입했습니다! 현재 3위.");
    }

    @Test
    @DisplayName("모르는 보드·기간 형식은 원문을 그대로 쓴다")
    void shouldFallbackToRawCodes_whenBoardOrPeriodUnknown() {
        // when
        PushMessage message = renderer.render(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null, Map.of(
                "gymName", "암장A", "board", "NEW_BOARD", "periodType", "WEEK", "periodKey", "W42")));

        // then
        assertThat(message.body()).isEqualTo("암장A WEEK NEW_BOARD 보드 TOP 3에 진입했습니다!");
    }

    @Test
    @DisplayName("PB 갱신은 난이도명을 쓰고 기록 ID 를 recordId data 로 싣는다")
    void shouldRenderPersonalBestUpdated_withDifficultyNameAndRecordId() {
        // when
        PushMessage message = renderer.render(achievement(NotificationType.PERSONAL_BEST_UPDATED, 55L, Map.of(
                "scoreValue", "7", "standardDifficultyId", "9", "difficultyName", "V5", "climbDate", "2026-10-20")));

        // then
        assertThat(message.title()).isEqualTo("개인 최고 난이도 갱신");
        assertThat(message.body()).isEqualTo("V5 완등으로 개인 최고 난이도를 갱신했습니다!");
        assertThat(message.data()).containsEntry("recordId", "55").containsEntry("scoreValue", "7")
                .containsEntry("difficultyName", "V5").containsEntry("climbDate", "2026-10-20");
    }

    @Test
    @DisplayName("payload 가 type·참조 ID 와 같은 키를 가져도 data 의 예약 키를 덮어쓰지 않는다")
    void shouldKeepReservedKeys_whenPayloadCollides() {
        // when
        PushMessage message = renderer.render(achievement(NotificationType.PERSONAL_BEST_UPDATED, 55L,
                Map.of("type", "HACKED", "recordId", "999", "notificationId", "0", "scoreValue", "7")));

        // then
        assertThat(message.data()).containsEntry("type", "PERSONAL_BEST_UPDATED")
                .containsEntry("recordId", "55")
                .containsEntry("notificationId", "100")
                .containsEntry("scoreValue", "7");
    }

    @ParameterizedTest
    @EnumSource(NotificationType.class)
    @DisplayName("모든 알림 종류가 비어 있지 않은 제목·본문과 type data 를 갖는다")
    void shouldRenderNonEmptyMessage_forEveryType(NotificationType type) {
        // given
        stubActor("판다");
        stubCrew("초보 모임");

        // when
        PushMessage message = renderer.render(notification(type, 10L, 77L, CREW_ID));

        // then
        assertThat(message.title()).isNotBlank();
        assertThat(message.body()).isNotBlank();
        assertThat(message.data()).containsEntry("type", type.name());
    }

    @Test
    @DisplayName("투표 마감 임박은 남은 시간과 현재 순위를 문구에 넣고 회차 ID 를 data 에 싣는다")
    void shouldRenderVotingEndingSoon_withHoursLeftAndRank() {
        // when
        PushMessage m = renderer.render(contest(NotificationType.CONTEST_VOTING_ENDING_SOON, 12L,
                Map.of("rank", "23", "hoursLeft", "6")));

        // then
        assertThat(m.title()).isEqualTo("투표 마감까지 6시간");
        assertThat(m.body()).isEqualTo("지금 내 후보는 23위예요.");
        assertThat(m.data()).containsEntry("contestRoundId", "12").containsEntry("type", "CONTEST_VOTING_ENDING_SOON");
    }

    @Test
    @DisplayName("결과 발표는 회차 라벨과 최종 순위를 문구에 넣는다")
    void shouldRenderResultAnnounced_withRoundLabelAndRank() {
        // when
        PushMessage m = renderer.render(contest(NotificationType.CONTEST_RESULT_ANNOUNCED, 9L,
                Map.of("rank", "23", "month", "9", "weekOfMonth", "3")));

        // then
        assertThat(m.title()).isEqualTo("9월 셋째 주 결과가 나왔어요");
        assertThat(m.body()).isEqualTo("내 후보는 최종 23위예요. 다음 주 후보로 다시 도전해보세요.");
    }

    @ParameterizedTest
    @CsvSource({"1, 화제의 클라이머 #1에 올랐어요", "2, 화제의 클라이머 TOP 3에 올랐어요", "3, 화제의 클라이머 TOP 3에 올랐어요"})
    @DisplayName("수상 제목은 1위만 #1, 2·3위는 TOP 3 이다")
    void shouldRenderAwardedTitle_byRank(String rank, String expectedTitle) {
        // when
        PushMessage m = renderer.render(contest(NotificationType.CONTEST_AWARDED, 9L, Map.of("rank", rank)));

        // then
        assertThat(m.title()).isEqualTo(expectedTitle);
        assertThat(m.body()).isEqualTo("프로필에 뱃지가 추가됐어요.");
    }

    @Test
    @DisplayName("숫자가 없는 회차 알림은 시안 문구를 그대로 쓴다")
    void shouldRenderFixedCopy_whenContestTypeHasNoArgs() {
        // when
        PushMessage started = renderer.render(contest(NotificationType.CONTEST_VOTING_STARTED, 9L, Map.of()));
        PushMessage excluded = renderer.render(contest(NotificationType.CONTEST_ENTRY_EXCLUDED, 9L, Map.of()));
        PushMessage recruitment = renderer.render(contest(NotificationType.CONTEST_RECRUITMENT_ENDING_SOON, 9L, Map.of()));

        // then
        assertThat(started.title()).isEqualTo("내 후보 투표가 시작됐어요");
        assertThat(started.body()).isEqualTo("일요일 23:59까지 투표를 받아요. 친구에게 알려볼까요?");
        assertThat(excluded.title()).isEqualTo("내 후보가 투표에서 제외됐어요");
        assertThat(excluded.body()).isEqualTo("신고 검토 결과 운영 정책에 맞지 않는 영상으로 확인됐어요. 사용한 Credit은 돌려드리지 않아요.");
        assertThat(recruitment.title()).isEqualTo("다음 주 후보 모집이 곧 마감돼요");
        assertThat(recruitment.body()).isEqualTo("오늘 23:59까지 등록할 수 있어요.");
    }

    @Test
    @DisplayName("회차 알림에 순위·남은 시간·주차가 없으면 숫자 없는 대체 문구를 쓴다")
    void shouldUseFallbackCopy_whenContestArgsMissing() {
        // when
        PushMessage endingSoon = renderer.render(contest(NotificationType.CONTEST_VOTING_ENDING_SOON, 12L, Map.of()));
        PushMessage result = renderer.render(contest(NotificationType.CONTEST_RESULT_ANNOUNCED, 9L, Map.of()));

        // then
        assertThat(endingSoon.title()).isEqualTo("투표가 곧 마감돼요");
        assertThat(endingSoon.body()).isEqualTo("마지막까지 응원을 모아보세요.");
        assertThat(result.title()).isEqualTo("화제의 클라이머 결과가 나왔어요");
        assertThat(result.body()).isEqualTo("다음 주 후보로 다시 도전해보세요.");
    }

    @Test
    @DisplayName("영어 사용자는 회차 알림도 영어 문구와 영어 월 이름을 받는다")
    void shouldRenderEnglishContest_whenRecipientLanguageIsEnglish() {
        // given
        stubEnglish();

        // when
        PushMessage endingSoon = renderer.render(contest(NotificationType.CONTEST_VOTING_ENDING_SOON, 12L,
                Map.of("rank", "23", "hoursLeft", "6")));
        PushMessage result = renderer.render(contest(NotificationType.CONTEST_RESULT_ANNOUNCED, 9L,
                Map.of("rank", "23", "month", "9", "weekOfMonth", "3")));
        PushMessage awarded = renderer.render(contest(NotificationType.CONTEST_AWARDED, 9L, Map.of("rank", "1")));

        // then
        assertThat(endingSoon.title()).isEqualTo("Voting ends in 6h");
        assertThat(endingSoon.body()).isEqualTo("Your entry is currently #23.");
        assertThat(result.title()).isEqualTo("Results for week 3 of September are in");
        assertThat(result.body()).isEqualTo("Your entry finished #23. Try again as an entry next week.");
        assertThat(awarded.title()).isEqualTo("You're the #1 Hot Climber");
    }

    @Test
    @DisplayName("묶음이면 대표 문구 끝에 나머지 건수를 붙이고, 1건이면 붙이지 않는다")
    void shouldAppendRemainingCount_whenBundleHasMoreThanOne() {
        // given
        Notification tier = achievement(NotificationType.TIER_PROMOTED, null, Map.of("tier", "SILVER", "division", "3"));

        // when
        PushMessage bundled = renderer.render(tier, 3);
        PushMessage single = renderer.render(tier, 1);

        // then
        assertThat(bundled.title()).isEqualTo("티어 승급");
        assertThat(bundled.body()).isEqualTo("실버 III 티어로 승급했습니다! 외 2건");
        assertThat(single.body()).isEqualTo("실버 III 티어로 승급했습니다!");
    }

    @ParameterizedTest
    @EnumSource(NotificationType.class)
    @DisplayName("payload·행위자·크루가 모두 비어도 채워지지 않은 인자 자리({이름})가 문구에 남지 않는다")
    void shouldLeaveNoUnfilledArgument_whenEverythingMissing(NotificationType type) {
        // given
        given(userApi.getUsersByIds(List.of(ACTOR_ID))).willReturn(List.of());
        given(crewApi.findByIdOptional(CREW_ID)).willReturn(Optional.empty());

        // when
        PushMessage message = renderer.render(Notification.of(100L, RECIPIENT_ID, ACTOR_ID, type, null, null, CREW_ID,
                Map.of(), "k", false, CREATED_AT), 2);

        // then
        assertThat(message.title()).doesNotContain("{", "}");
        assertThat(message.body()).doesNotContain("{", "}");
    }

    @Test
    @DisplayName("문구 인자를 만드는 쪽이 없는 알림 종류가 있으면 생성(기동)이 실패한다")
    void shouldFailToCreate_whenVariablesMissingForSomeType() {
        // given
        List<NotificationMessageVariables> withoutOne = NotificationMessageVariablesFixtures.all().stream()
                .filter(variables -> !variables.types().contains(NotificationType.TIER_PROMOTED))
                .toList();

        // when & then
        assertThatThrownBy(() -> new NotificationMessageRenderer(new NotificationMessageCatalog(), withoutOne,
                new NotificationLanguageResolver(languageUserApi), userApi, crewApi))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TIER_PROMOTED");
    }

    @Test
    @DisplayName("한 알림 종류를 두 곳에서 맡으면 생성(기동)이 실패한다")
    void shouldFailToCreate_whenVariablesDuplicatedForSomeType() {
        // given
        List<NotificationMessageVariables> duplicated = new java.util.ArrayList<>(NotificationMessageVariablesFixtures.all());
        duplicated.add(NotificationMessageVariablesFixtures.all().getFirst());

        // when & then
        assertThatThrownBy(() -> new NotificationMessageRenderer(new NotificationMessageCatalog(), duplicated,
                new NotificationLanguageResolver(languageUserApi), userApi, crewApi))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("duplicated");
    }

    @Test
    @DisplayName("목록용 문구는 넘겨받은 이름 맵만 쓰고 행위자·크루를 다시 조회하지 않는다")
    void shouldUsePrefetchedNamesWithoutLookup_whenRenderingText() {
        // given
        Notification joinRequest = notification(NotificationType.CREW_JOIN_REQUESTED, null, null, CREW_ID);

        // when
        NotificationText text = renderer.renderText(joinRequest, SupportedLanguage.KO,
                Map.of(ACTOR_ID, "신청자"), Map.of(CREW_ID, "초보 모임"));
        NotificationText unknown = renderer.renderText(joinRequest, SupportedLanguage.KO, Map.of(), Map.of());

        // then
        assertThat(text).isEqualTo(new NotificationText("크루 가입 신청", "신청자님이 초보 모임 크루에 가입을 신청했습니다."));
        assertThat(unknown.body()).isEqualTo("알 수 없는 사용자님이 알 수 없는 크루 크루에 가입을 신청했습니다.");
        then(userApi).shouldHaveNoInteractions();
        then(crewApi).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("영어 사용자는 영어 문구를 받고, 성취 문구는 영어 어순(보드 → 암장)과 Champion 괄호 앞 공백을 쓴다")
    void shouldRenderEnglishAchievements_whenRecipientLanguageIsEnglish() {
        // given
        stubEnglish();

        // when
        PushMessage tier = renderer.render(achievement(NotificationType.TIER_PROMOTED, null,
                Map.of("tier", "SILVER", "division", "3")));
        PushMessage band = renderer.render(achievement(NotificationType.LEADERBOARD_BAND_ENTERED, null,
                Map.of("band", "10", "rank", "7")));
        PushMessage first = renderer.render(achievement(NotificationType.LEADERBOARD_BAND_ENTERED, null,
                Map.of("band", "1", "rank", "1")));
        PushMessage champion = renderer.render(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null,
                champion("COLOR", "RED")));
        PushMessage pb = renderer.render(achievement(NotificationType.PERSONAL_BEST_UPDATED, 55L,
                Map.of("scoreValue", "7", "difficultyName", "V5")));

        // then
        assertThat(tier.title()).isEqualTo("Tier up");
        assertThat(tier.body()).isEqualTo("You've been promoted to Silver III!");
        assertThat(band.body()).isEqualTo("You entered the overall leaderboard Top 10! Now #7.");
        assertThat(first.body()).isEqualTo("You're #1 on the overall leaderboard!");
        assertThat(champion.body())
                .isEqualTo("You entered the Top 3 on the Monthly Champion (Red) board at 더클라임 강남! Now #3.");
        assertThat(pb.body()).isEqualTo("You set a new personal best with a V5 send!");
    }

    @Test
    @DisplayName("영어 묶음은 나머지 건수를 (+n more) 로 붙인다")
    void shouldAppendRemainingCountInEnglish_whenBundleHasMoreThanOne() {
        // given
        stubEnglish();
        Notification tier = achievement(NotificationType.TIER_PROMOTED, null, Map.of("tier", "MASTER"));

        // when
        PushMessage bundled = renderer.render(tier, 3);
        PushMessage single = renderer.render(tier, 1);

        // then
        assertThat(bundled.body()).isEqualTo("You've been promoted to Master! (+2 more)");
        assertThat(single.body()).isEqualTo("You've been promoted to Master!");
    }

    @Test
    @DisplayName("영어 사용자의 소셜 알림과 값이 빠진 성취는 영어 대체 표기를 쓴다")
    void shouldUseEnglishFallbacks_whenValuesMissing() {
        // given
        Notification joinRequest = notification(NotificationType.CREW_JOIN_REQUESTED, null, null, CREW_ID);

        // when
        NotificationText known = renderer.renderText(joinRequest, SupportedLanguage.EN,
                Map.of(ACTOR_ID, "Panda"), Map.of(CREW_ID, "Beginners"));
        NotificationText unknown = renderer.renderText(joinRequest, SupportedLanguage.EN, Map.of(), Map.of());
        NotificationText tier = renderer.renderText(achievement(NotificationType.TIER_PROMOTED, null, Map.of()),
                SupportedLanguage.EN, Map.of(), Map.of());
        NotificationText segment = renderer.renderText(achievement(NotificationType.SEGMENT_TOP3_ENTERED, null,
                Map.of("board", "KOG", "periodType", "YEAR")), SupportedLanguage.EN, Map.of(), Map.of());

        // then
        assertThat(known).isEqualTo(new NotificationText("Crew join request", "Panda requested to join Beginners."));
        assertThat(unknown.body()).isEqualTo("Unknown user requested to join Unknown crew.");
        assertThat(tier.body()).isEqualTo("You've been promoted to a new tier!");
        assertThat(segment.body()).isEqualTo("You entered the Top 3 on the Yearly KOG board at a gym!");
    }

    @ParameterizedTest
    @EnumSource(NotificationType.class)
    @DisplayName("영어도 모든 알림 종류에서 채워지지 않은 인자 자리({이름})가 문구에 남지 않는다")
    void shouldLeaveNoUnfilledArgumentInEnglish_whenEverythingMissing(NotificationType type) {
        // when
        NotificationText text = renderer.renderText(Notification.of(100L, RECIPIENT_ID, ACTOR_ID, type, null, null,
                CREW_ID, Map.of(), "k", false, CREATED_AT), SupportedLanguage.EN, Map.of(), Map.of());

        // then
        assertThat(text.title()).isNotBlank().doesNotContain("{", "}");
        assertThat(text.body()).isNotBlank().doesNotContain("{", "}");
    }

    private void stubEnglish() {
        given(languageUserApi.getLanguageTag(RECIPIENT_ID)).willReturn(Optional.of("en"));
    }

    private void stubActor(String nickname) {
        given(userApi.getUsersByIds(List.of(ACTOR_ID)))
                .willReturn(List.of(new UserResponse(ACTOR_ID, nickname, null, null, "USER")));
    }

    private void stubCrew(String name) {
        given(crewApi.findByIdOptional(CREW_ID)).willReturn(Optional.of(new CrewResponse(
                CREW_ID, name, null, null, 1L, "APPROVAL", 20, 1, "ACTIVE", null, null, null, null, null)));
    }

    private static Notification notification(NotificationType type, Long recordId, Long commentId, Long crewId) {
        return Notification.of(100L, RECIPIENT_ID, ACTOR_ID, type, recordId, commentId, crewId, null, "k", false, CREATED_AT);
    }

    private static Notification contest(NotificationType type, Long contestRoundId, Map<String, String> payload) {
        return Notification.of(100L, RECIPIENT_ID, null, type, null, null, null, contestRoundId, payload, "k", false,
                CREATED_AT);
    }

    private static Notification achievement(NotificationType type, Long recordId, Map<String, String> payload) {
        return Notification.of(100L, RECIPIENT_ID, null, type, recordId, null, null, payload, "k", false, CREATED_AT);
    }

    private static Map<String, String> champion(String namingType, String difficultyName) {
        return Map.of("gymId", "12", "gymName", "더클라임 강남", "board", "CHAMPION", "periodType", "MONTH",
                "periodKey", "2026-10", "gymDifficultyId", "40", "difficultyNamingType", namingType,
                "difficultyName", difficultyName, "rank", "3");
    }

    private static java.util.Map.Entry<String, String> entry(String key, String value) {
        return java.util.Map.entry(key, value);
    }
}
