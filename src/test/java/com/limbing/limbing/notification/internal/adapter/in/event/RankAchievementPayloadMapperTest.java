package com.limbing.limbing.notification.internal.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.limbing.limbing.notification.internal.application.dto.NotificationCommand;
import com.limbing.limbing.notification.internal.domain.NotificationType;
import com.limbing.limbing.rank.RankAchievement;

@DisplayName("RankAchievementPayloadMapper 단위 테스트")
class RankAchievementPayloadMapperTest {

    private static final Long USER_ID = 7L;

    /** notifications.dedup_key 컬럼 길이(V80). */
    private static final int DEDUP_KEY_MAX_LENGTH = 120;

    @Test
    @DisplayName("티어 승급은 행위자 없이 tier·division·ratingScore payload 와 occurrenceKey 기반 dedup 키를 만든다")
    void shouldMapTierPromoted_toPayloadAndDedupKey() {
        // given
        RankAchievement achievement = new RankAchievement.TierPromoted("7:3", "SILVER", 3, new BigDecimal("200.0"));

        // when
        NotificationCommand command = RankAchievementPayloadMapper.toCommand(USER_ID, achievement);

        // then
        assertThat(command.recipientId()).isEqualTo(USER_ID);
        assertThat(command.actorId()).isNull();
        assertThat(command.type()).isEqualTo(NotificationType.TIER_PROMOTED);
        assertThat(command.recordId()).isNull();
        assertThat(command.payload()).containsOnly(
                entry("tier", "SILVER"), entry("division", "3"), entry("ratingScore", "200.0"));
        assertThat(command.dedupKey()).isEqualTo("TIER_PROMOTED:7:3");
    }

    @Test
    @DisplayName("단일 디비전 티어는 division 키를 싣지 않는다")
    void shouldOmitDivision_whenDivisionNull() {
        // when
        NotificationCommand command = RankAchievementPayloadMapper.toCommand(USER_ID,
                new RankAchievement.TierPromoted("7:4", "MASTER", null, new BigDecimal("11000.0")));

        // then
        assertThat(command.payload()).containsOnlyKeys("tier", "ratingScore");
    }

    @Test
    @DisplayName("리더보드 구간 진입은 band·rank payload 를 만든다")
    void shouldMapLeaderboardBandEntered_toBandAndRank() {
        // when
        NotificationCommand command = RankAchievementPayloadMapper.toCommand(USER_ID,
                new RankAchievement.LeaderboardBandEntered("7:5", 10, 7L));

        // then
        assertThat(command.type()).isEqualTo(NotificationType.LEADERBOARD_BAND_ENTERED);
        assertThat(command.payload()).containsOnly(entry("band", "10"), entry("rank", "7"));
        assertThat(command.dedupKey()).isEqualTo("LEADERBOARD_BAND_ENTERED:7:5");
    }

    @Test
    @DisplayName("세그먼트 TOP3 진입은 암장·보드·기간·순위를 싣고, Champion 만 난이도 ID·표기를 싣는다")
    void shouldMapSegmentTop3Entered_toGymBoardPeriod() {
        // when
        NotificationCommand kog = RankAchievementPayloadMapper.toCommand(USER_ID, new RankAchievement.SegmentTop3Entered(
                "7:12:K:M:2026-10:0:1", 12L, "더클라임 강남", "KOG", "MONTH", "2026-10", null, null, null, 2L));
        NotificationCommand champion = RankAchievementPayloadMapper.toCommand(USER_ID, new RankAchievement.SegmentTop3Entered(
                "7:12:C:Y:2026:40:1", 12L, "더클라임 강남", "CHAMPION", "YEAR", "2026", 40L, "COLOR", "RED", 1L));

        // then
        assertThat(kog.type()).isEqualTo(NotificationType.SEGMENT_TOP3_ENTERED);
        assertThat(kog.payload()).containsOnly(
                entry("gymId", "12"), entry("gymName", "더클라임 강남"), entry("board", "KOG"),
                entry("periodType", "MONTH"), entry("periodKey", "2026-10"), entry("rank", "2"));
        assertThat(champion.payload()).containsEntry("gymDifficultyId", "40").containsEntry("periodKey", "2026")
                .containsEntry("difficultyNamingType", "COLOR").containsEntry("difficultyName", "RED");
    }

    @Test
    @DisplayName("PB 갱신은 기록 ID 를 recordId 참조로 싣고 payload 에는 중복으로 넣지 않는다")
    void shouldPutRecordIdInReference_whenPersonalBestUpdated() {
        // when
        NotificationCommand command = RankAchievementPayloadMapper.toCommand(USER_ID, new RankAchievement.PersonalBestUpdated(
                "7:6", 7, 9L, "V5", 55L, LocalDate.of(2026, 10, 20)));

        // then
        assertThat(command.type()).isEqualTo(NotificationType.PERSONAL_BEST_UPDATED);
        assertThat(command.recordId()).isEqualTo(55L);
        assertThat(command.payload()).containsOnly(
                entry("scoreValue", "7"), entry("standardDifficultyId", "9"),
                entry("difficultyName", "V5"), entry("climbDate", "2026-10-20"));
    }

    @Test
    @DisplayName("ID 가 모두 최대 자릿수인 세그먼트 occurrenceKey 여도 dedup 키가 컬럼 길이 120자를 넘지 않는다")
    void shouldFitDedupKeyColumn_whenSegmentKeyHasMaximumDigits() {
        // given - {userId}:{gymId}:{K|P|C}:{M|Y}:{periodKey}:{difficultyKey}:{enteredCount}
        String maxLong = String.valueOf(Long.MAX_VALUE);
        String maxInt = String.valueOf(Integer.MAX_VALUE);
        String occurrenceKey = String.join(":", maxLong, maxLong, "C", "M", "2026-10", maxLong, maxInt);
        RankAchievement achievement = new RankAchievement.SegmentTop3Entered(
                occurrenceKey, Long.MAX_VALUE, "암장", "CHAMPION", "MONTH", "2026-10", Long.MAX_VALUE, "LABEL", "V5", 3L);

        // when
        NotificationCommand command = RankAchievementPayloadMapper.toCommand(Long.MAX_VALUE, achievement);

        // then
        assertThat(command.dedupKey()).hasSizeLessThanOrEqualTo(DEDUP_KEY_MAX_LENGTH);
    }

    @Test
    @DisplayName("A·B·D 의 {userId}:{seq} occurrenceKey 는 가장 긴 유형명과 붙여도 120자를 넘지 않는다")
    void shouldFitDedupKeyColumn_whenSequenceKeyHasMaximumDigits() {
        // given
        String occurrenceKey = Long.MAX_VALUE + ":" + Long.MAX_VALUE;

        // when
        NotificationCommand command = RankAchievementPayloadMapper.toCommand(Long.MAX_VALUE,
                new RankAchievement.LeaderboardBandEntered(occurrenceKey, 100, 100L));

        // then
        assertThat(command.dedupKey()).hasSizeLessThanOrEqualTo(DEDUP_KEY_MAX_LENGTH);
    }

    private static java.util.Map.Entry<String, String> entry(String key, String value) {
        return java.util.Map.entry(key, value);
    }
}
