package com.limbing.limbing.rank.internal.celebration.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.limbing.limbing.user.Tier;

@DisplayName("티어 승급 연출 판정 규칙")
class TierCelebrationTest {

    @Nested
    @DisplayName("pending 판정")
    class Pending {

        @ParameterizedTest(name = "현재 {0} · 축하한 티어 {1} → pending {2}")
        @CsvSource(nullValues = "null", value = {
                "null,    null,   false",
                "BRONZE,  null,   false",
                "SILVER,  null,   true",
                "MASTER,  null,   true",
                "GOLD,    SILVER, true",
                "GOLD,    GOLD,   false",
                "SILVER,  GOLD,   false",
                "EMERALD, SILVER, true",
                "BRONZE,  SILVER, false",
        })
        void shouldBePending_onlyWhenCurrentTierAboveBronzeAndAboveCelebrated(Tier current, Tier celebrated,
                                                                              boolean expected) {
            // when
            boolean pending = TierCelebration.isPending(current, celebrated);

            // then
            assertThat(pending).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("레이팅 평가 뒤 자동 갱신")
    class AdjustedByCurrentTier {

        @Test
        @DisplayName("언랭크로 돌아가면 null 로 내린다")
        void shouldResetToNull_whenUnranked() {
            // when
            Tier adjusted = TierCelebration.adjustedByCurrentTier(null, Tier.GOLD);

            // then
            assertThat(adjusted).isNull();
        }

        @Test
        @DisplayName("브론즈 첫 배치는 브론즈로 채운다")
        void shouldFillBronze_whenFirstPlacedAtBronze() {
            // when
            Tier adjusted = TierCelebration.adjustedByCurrentTier(Tier.BRONZE, null);

            // then
            assertThat(adjusted).isEqualTo(Tier.BRONZE);
        }

        @Test
        @DisplayName("브론즈 위로 첫 배치되면 비워 둔다 — 연출을 본 뒤 seen 이 채운다")
        void shouldStayNull_whenFirstPlacedAboveBronze() {
            // when
            Tier adjusted = TierCelebration.adjustedByCurrentTier(Tier.SILVER, null);

            // then
            assertThat(adjusted).isNull();
        }

        @Test
        @DisplayName("강등하면 현재 티어로 내린다")
        void shouldLowerToCurrent_whenDemoted() {
            // when
            Tier adjusted = TierCelebration.adjustedByCurrentTier(Tier.SILVER, Tier.GOLD);

            // then
            assertThat(adjusted).isEqualTo(Tier.SILVER);
        }

        @ParameterizedTest(name = "현재 {0} · 축하한 티어 {1} 은 그대로")
        @CsvSource({"GOLD, GOLD", "EMERALD, GOLD", "BRONZE, BRONZE"})
        void shouldKeep_whenSameOrPromoted(Tier current, Tier celebrated) {
            // when
            Tier adjusted = TierCelebration.adjustedByCurrentTier(current, celebrated);

            // then
            assertThat(adjusted).isEqualTo(celebrated);
        }
    }

    @Nested
    @DisplayName("연출을 본 뒤 갱신")
    class Seen {

        @Test
        @DisplayName("저장값이 없으면 받은 티어로 채운다")
        void shouldSet_whenNothingCelebrated() {
            assertThat(TierCelebration.seen(Tier.SILVER, null)).isEqualTo(Tier.SILVER);
        }

        @Test
        @DisplayName("받은 티어가 더 높으면 덮어쓴다")
        void shouldOverwrite_whenSeenTierHigher() {
            assertThat(TierCelebration.seen(Tier.GOLD, Tier.SILVER)).isEqualTo(Tier.GOLD);
        }

        @ParameterizedTest(name = "받은 {0} · 저장 {1} 은 무시")
        @CsvSource({"GOLD, GOLD", "SILVER, GOLD"})
        void shouldIgnore_whenSeenTierSameOrLower(Tier seen, Tier celebrated) {
            assertThat(TierCelebration.seen(seen, celebrated)).isEqualTo(celebrated);
        }
    }
}
