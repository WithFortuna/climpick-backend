package com.limbing.limbing.notification.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("NotificationType 단위 테스트")
class NotificationTypeTest {

    @Test
    @DisplayName("알림 종류는 설계 문서의 9개와 랭크 성취 4개, 화제의 클라이머 6개를 합친 19개다")
    void shouldHaveNineteenTypes() {
        assertThat(NotificationType.values()).hasSize(19);
    }

    @ParameterizedTest
    @CsvSource({
        "RECORD_LIKED, LIKE",
        "COMMENT_LIKED, LIKE",
        "COMMENT_CREATED, COMMENT",
        "REPLY_CREATED, COMMENT",
        "USER_FOLLOWED, FOLLOW",
        "CREW_JOIN_REQUESTED, CREW",
        "CREW_APPLICATION_APPROVED, CREW",
        "CREW_APPLICATION_REJECTED, CREW",
        "CREW_MEMBER_EXPELLED, CREW",
        "TIER_PROMOTED, ACHIEVEMENT",
        "LEADERBOARD_BAND_ENTERED, ACHIEVEMENT",
        "SEGMENT_TOP3_ENTERED, ACHIEVEMENT",
        "PERSONAL_BEST_UPDATED, ACHIEVEMENT",
        "CONTEST_VOTING_STARTED, CONTEST",
        "CONTEST_VOTING_ENDING_SOON, CONTEST",
        "CONTEST_RESULT_ANNOUNCED, CONTEST",
        "CONTEST_AWARDED, CONTEST",
        "CONTEST_ENTRY_EXCLUDED, CONTEST",
        "CONTEST_RECRUITMENT_ENDING_SOON, CONTEST"
    })
    @DisplayName("알림 종류는 설계 문서의 카테고리에 매핑된다")
    void shouldMapToCategory_whenTypeGiven(NotificationType type, NotificationCategory expected) {
        assertThat(type.category()).isEqualTo(expected);
    }
}
