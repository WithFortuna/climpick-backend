package com.limbing.limbing.rank;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.events.core.EventSerializer;

import com.limbing.limbing.rank.RankAchievement.LeaderboardBandEntered;
import com.limbing.limbing.rank.RankAchievement.PersonalBestUpdated;
import com.limbing.limbing.rank.RankAchievement.SegmentTop3Entered;
import com.limbing.limbing.rank.RankAchievement.TierPromoted;
import com.limbing.limbing.rank.internal.achievement.event.RatingAppliedEvent;
import com.limbing.limbing.record.RecordPublishedEvent;
import com.limbing.limbing.support.IntegrationTestSupport;

/**
 * 랭크 성취 이벤트가 event publication 저장 형식(Modulith {@link EventSerializer})으로 왕복하는지 본다 (RANK-008).
 *
 * <p>publication 은 JSON 으로 저장됐다가 재발행 때 역직렬화된다. sealed 계층의 실제 타입을 잃으면 재발행이
 * 역직렬화에서 실패해 미완료 행이 쌓이고, 실패 행 재발행이 다른 모듈까지 막힌다.
 */
@DisplayName("랭크 성취 이벤트 직렬화 왕복 통합 테스트")
class RankAchievementSerializationIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private EventSerializer eventSerializer;

    @Test
    @DisplayName("성취 묶음 이벤트가 하위 타입 4종을 잃지 않고 왕복한다")
    void shouldRoundTripAllAchievementKinds_whenUnlockedEventSerialized() {
        // given
        RankAchievementsUnlockedEvent event = new RankAchievementsUnlockedEvent(7L,
                Instant.parse("2026-10-21T01:02:03.456Z"), List.of(
                new TierPromoted("7:3", "SILVER", 3, new BigDecimal("210.5")),
                new LeaderboardBandEntered("7:3", 10, 8L),
                new SegmentTop3Entered("7:12:C:M:2026-10:40:1", 12L, "강남암장", "CHAMPION", "MONTH", "2026-10", 40L,
                        "COLOR", "RED", 2L),
                new PersonalBestUpdated("7:3", 50, 6L, "V5", 99L, LocalDate.of(2026, 10, 20))));

        // when
        Object serialized = eventSerializer.serialize(event);
        RankAchievementsUnlockedEvent restored =
                eventSerializer.deserialize(serialized, RankAchievementsUnlockedEvent.class);

        // then
        assertThat(restored).isEqualTo(event);
        assertThat(restored.achievements()).extracting(RankAchievement::priority).containsExactly(1, 2, 3, 4);
        assertThat(serialized.toString())
                .contains("\"kind\":\"TIER_PROMOTED\"", "\"kind\":\"LEADERBOARD_BAND_ENTERED\"",
                        "\"kind\":\"SEGMENT_TOP3_ENTERED\"", "\"kind\":\"PERSONAL_BEST_UPDATED\"")
                .doesNotContain("priority");
    }

    @Test
    @DisplayName("난이도 표기 필드가 생기기 전에 저장된 세그먼트 성취도 읽히고 두 필드는 null 이다")
    void shouldDeserializeLegacySegmentAchievement_whenNamingFieldsAbsent() {
        // given - 필드 추가 전 publication 의 JSON
        RankAchievementsUnlockedEvent current = new RankAchievementsUnlockedEvent(7L,
                Instant.parse("2026-10-21T01:02:03.456Z"), List.of(new SegmentTop3Entered(
                "7:12:K:M:2026-10:0:1", 12L, "강남암장", "KOG", "MONTH", "2026-10", null, null, null, 2L)));
        String legacy = eventSerializer.serialize(current).toString()
                .replace("\"difficultyNamingType\":null,", "")
                .replace("\"difficultyName\":null,", "");

        // when
        RankAchievementsUnlockedEvent restored =
                eventSerializer.deserialize(legacy, RankAchievementsUnlockedEvent.class);

        // then
        assertThat(legacy).doesNotContain("difficultyNamingType", "difficultyName");
        assertThat(restored).isEqualTo(current);
    }

    @Test
    @DisplayName("레이팅 반영 이벤트가 왕복한다")
    void shouldRoundTrip_whenRatingAppliedEventSerialized() {
        // given
        RatingAppliedEvent event = new RatingAppliedEvent(42L);

        // when
        RatingAppliedEvent restored =
                eventSerializer.deserialize(eventSerializer.serialize(event), RatingAppliedEvent.class);

        // then
        assertThat(restored).isEqualTo(event);
    }

    @Test
    @DisplayName("기록 공개 이벤트가 왕복한다")
    void shouldRoundTrip_whenRecordPublishedEventSerialized() {
        // given
        RecordPublishedEvent event = new RecordPublishedEvent(1L, 2L, 3L, null, LocalDate.of(2026, 10, 21));

        // when
        RecordPublishedEvent restored =
                eventSerializer.deserialize(eventSerializer.serialize(event), RecordPublishedEvent.class);

        // then
        assertThat(restored).isEqualTo(event);
    }

    @Test
    @DisplayName("난이도·등반일이 없는 기록 공개 이벤트도 null 을 유지한 채 왕복한다")
    void shouldRoundTripNullFields_whenRecordPublishedEventHasNoDifficultyAndDate() {
        // given
        RecordPublishedEvent event = new RecordPublishedEvent(1L, 2L, 3L, null, null);

        // when
        RecordPublishedEvent restored =
                eventSerializer.deserialize(eventSerializer.serialize(event), RecordPublishedEvent.class);

        // then
        assertThat(restored).isEqualTo(event);
        assertThat(restored.gymDifficultyId()).isNull();
        assertThat(restored.climbDate()).isNull();
    }
}
