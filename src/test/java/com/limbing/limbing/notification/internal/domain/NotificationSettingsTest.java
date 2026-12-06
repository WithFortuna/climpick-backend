package com.limbing.limbing.notification.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.limbing.limbing.notification.internal.application.dto.UpdateNotificationSettingsRequest;

@DisplayName("NotificationSettings 도메인 단위 테스트")
class NotificationSettingsTest {

    private static final Long USER_ID = 1L;

    @Test
    @DisplayName("기본 설정은 푸시와 모든 카테고리가 켜져 있다")
    void shouldEnableEverything_whenDefaults() {
        // when
        NotificationSettings settings = NotificationSettings.defaults(USER_ID);

        // then
        assertThat(settings.getUserId()).isEqualTo(USER_ID);
        assertThat(settings.isPushEnabled()).isTrue();
        assertThat(settings.isLikeEnabled()).isTrue();
        assertThat(settings.isCommentEnabled()).isTrue();
        assertThat(settings.isFollowEnabled()).isTrue();
        assertThat(settings.isCrewEnabled()).isTrue();
        assertThat(settings.isAchievementEnabled()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(NotificationCategory.class)
    @DisplayName("기본 설정은 모든 카테고리를 허용한다")
    void shouldAllowEveryCategory_whenDefaults(NotificationCategory category) {
        // given
        NotificationSettings settings = NotificationSettings.defaults(USER_ID);

        // when // then
        assertThat(settings.allows(category)).isTrue();
    }

    @Test
    @DisplayName("카테고리 스위치를 끄면 해당 카테고리만 거부하고 다른 카테고리는 유지한다")
    void shouldRejectOnlyDisabledCategory_whenCategorySwitchedOff() {
        // given
        NotificationSettings settings = NotificationSettings.of(USER_ID, true, false, true, true, true, true, true);

        // when // then
        assertThat(settings.allows(NotificationCategory.LIKE)).isFalse();
        assertThat(settings.allows(NotificationCategory.COMMENT)).isTrue();
        assertThat(settings.allows(NotificationCategory.FOLLOW)).isTrue();
        assertThat(settings.allows(NotificationCategory.CREW)).isTrue();
    }

    @Test
    @DisplayName("성취 스위치를 끄면 성취 카테고리만 거부하고 다른 카테고리는 유지한다")
    void shouldRejectOnlyAchievement_whenAchievementSwitchedOff() {
        // given
        NotificationSettings settings = NotificationSettings.of(USER_ID, true, true, true, true, true, false, true);

        // when // then
        assertThat(settings.allows(NotificationCategory.ACHIEVEMENT)).isFalse();
        assertThat(settings.allows(NotificationCategory.LIKE)).isTrue();
        assertThat(settings.allows(NotificationCategory.COMMENT)).isTrue();
        assertThat(settings.allows(NotificationCategory.FOLLOW)).isTrue();
        assertThat(settings.allows(NotificationCategory.CREW)).isTrue();
    }

    @Test
    @DisplayName("성취 스위치만 보낸 부분 갱신은 성취만 바꾸고 나머지를 유지한다")
    void shouldUpdateOnlyAchievement_whenOnlyAchievementProvided() {
        // given
        NotificationSettings current = NotificationSettings.of(USER_ID, false, true, false, true, true, true, true);

        // when
        NotificationSettings updated = current.update(
                new UpdateNotificationSettingsRequest(null, null, null, null, null, false, null));

        // then
        assertThat(updated.isAchievementEnabled()).isFalse();
        assertThat(updated.isPushEnabled()).isFalse();
        assertThat(updated.isLikeEnabled()).isTrue();
        assertThat(updated.isCommentEnabled()).isFalse();
        assertThat(updated.isFollowEnabled()).isTrue();
        assertThat(updated.isCrewEnabled()).isTrue();
    }

    @Test
    @DisplayName("성취 스위치만 보낸 변경 요청은 빈 요청이 아니다")
    void shouldNotBeEmpty_whenOnlyAchievementProvided() {
        // when // then
        assertThat(new UpdateNotificationSettingsRequest(null, null, null, null, null, false, null).isEmpty()).isFalse();
        assertThat(new UpdateNotificationSettingsRequest(null, null, null, null, null, null, null).isEmpty()).isTrue();
    }

    @Test
    @DisplayName("푸시 스위치를 꺼도 카테고리 허용 여부에는 영향이 없다")
    void shouldKeepCategoryAllowed_whenPushDisabled() {
        // given
        NotificationSettings settings = NotificationSettings.of(USER_ID, false, true, true, true, true, true, true);

        // when // then
        assertThat(settings.isPushEnabled()).isFalse();
        assertThat(settings.allows(NotificationCategory.LIKE)).isTrue();
    }

    @Test
    @DisplayName("부분 갱신은 보낸 필드만 바꾸고 null 필드는 기존 값을 유지한다")
    void shouldUpdateOnlyProvidedFields_whenPartialUpdate() {
        // given
        NotificationSettings current = NotificationSettings.of(USER_ID, true, true, false, true, true, true, true);
        UpdateNotificationSettingsRequest request =
                new UpdateNotificationSettingsRequest(false, null, null, false, null, null, null);

        // when
        NotificationSettings updated = current.update(request);

        // then
        assertThat(updated.getUserId()).isEqualTo(USER_ID);
        assertThat(updated.isPushEnabled()).isFalse();
        assertThat(updated.isLikeEnabled()).isTrue();
        assertThat(updated.isCommentEnabled()).isFalse();
        assertThat(updated.isFollowEnabled()).isFalse();
        assertThat(updated.isCrewEnabled()).isTrue();
        assertThat(updated.isAchievementEnabled()).isTrue();
    }

    @Test
    @DisplayName("부분 갱신은 원본 설정을 변경하지 않는다")
    void shouldNotMutateOriginal_whenUpdating() {
        // given
        NotificationSettings current = NotificationSettings.defaults(USER_ID);

        // when
        current.update(new UpdateNotificationSettingsRequest(false, false, false, false, false, false, false));

        // then
        assertThat(current.isPushEnabled()).isTrue();
        assertThat(current.isLikeEnabled()).isTrue();
        assertThat(current.isAchievementEnabled()).isTrue();
    }

    @Test
    @DisplayName("contest 카테고리는 contestEnabled 를 따른다")
    void shouldFollowContestEnabled_whenCategoryIsContest() {
        // given
        NotificationSettings off = NotificationSettings.of(USER_ID, true, true, true, true, true, true, false);

        // when // then
        assertThat(off.allows(NotificationCategory.CONTEST)).isFalse();
        assertThat(NotificationSettings.defaults(USER_ID).allows(NotificationCategory.CONTEST)).isTrue();
    }

    @Test
    @DisplayName("contestEnabled 를 보내지 않으면 기존 값을 유지한다")
    void shouldKeepContestEnabled_whenFieldOmitted() {
        // given
        NotificationSettings current = NotificationSettings.of(USER_ID, true, true, true, true, true, true, false);

        // when
        NotificationSettings updated = current.update(
                new UpdateNotificationSettingsRequest(false, null, null, null, null, null, null));

        // then
        assertThat(updated.isContestEnabled()).isFalse();
        assertThat(updated.isPushEnabled()).isFalse();
    }
}
