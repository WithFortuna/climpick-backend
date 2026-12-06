package com.limbing.limbing.rank.internal.tier;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.limbing.limbing.rank.internal.config.ProfileTierProperties.TierCutProperty;
import com.limbing.limbing.rank.internal.config.ProfileTierProperties;
import com.limbing.limbing.user.Tier;

/**
 * HISTORY-008 티어 판정. 구간이 하한 포함·상한 미포함이므로 모든 하한과 그 바로 아래 값을 함께 본다.
 */
@DisplayName("TierResolver 단위 테스트")
class TierResolverTest {

    /** config/profile.yml 의 D3 컷을 그대로 옮겨 적은 기대표. 판정 코드에서 유도하지 않는다. */
    private record ExpectedCut(BigDecimal floor, Tier tier, Integer division) {
    }

    private static final List<ExpectedCut> EXPECTED_CUTS = List.of(
            expected("0", Tier.BRONZE, 3),
            expected("70", Tier.BRONZE, 2),
            expected("140", Tier.BRONZE, 1),
            expected("200", Tier.SILVER, 3),
            expected("330", Tier.SILVER, 2),
            expected("460", Tier.SILVER, 1),
            expected("600", Tier.GOLD, 3),
            expected("900", Tier.GOLD, 2),
            expected("1200", Tier.GOLD, 1),
            expected("1500", Tier.EMERALD, 3),
            expected("2150", Tier.EMERALD, 2),
            expected("2800", Tier.EMERALD, 1),
            expected("3500", Tier.DIAMOND, 3),
            expected("4650", Tier.DIAMOND, 2),
            expected("5800", Tier.DIAMOND, 1),
            expected("7000", Tier.RUBY, 3),
            expected("8300", Tier.RUBY, 2),
            expected("9600", Tier.RUBY, 1),
            expected("11000", Tier.MASTER, null)
    );

    private static ExpectedCut expected(String floor, Tier tier, Integer division) {
        return new ExpectedCut(new BigDecimal(floor), tier, division);
    }

    private static final int SAMPLED = 10;

    private final TierResolver tierResolver = new TierResolver(productionProperties().toCuts());

    private static ProfileTierProperties productionProperties() {
        return new ProfileTierProperties(List.of(
                cut(Tier.BRONZE, "0", "70", "140"),
                cut(Tier.SILVER, "200", "330", "460"),
                cut(Tier.GOLD, "600", "900", "1200"),
                cut(Tier.EMERALD, "1500", "2150", "2800"),
                cut(Tier.DIAMOND, "3500", "4650", "5800"),
                cut(Tier.RUBY, "7000", "8300", "9600"),
                cut(Tier.MASTER, "11000")
        ));
    }

    private static TierCutProperty cut(Tier tier, String... floors) {
        return new TierCutProperty(tier, Stream.of(floors).map(BigDecimal::new).toList());
    }

    static Stream<Arguments> everyFloor() {
        return EXPECTED_CUTS.stream()
                .map(cut -> Arguments.of(cut.floor(), cut.tier(), cut.division()));
    }

    @ParameterizedTest(name = "{0} -> {1} {2}")
    @MethodSource("everyFloor")
    @DisplayName("하한과 같은 레이팅은 그 디비전에 속한다")
    void shouldResolveThatDivision_whenRatingEqualsItsFloor(BigDecimal floor, Tier tier, Integer division) {
        // given
        // when
        TierRank response = tierResolver.resolve(floor, SAMPLED);

        // then
        assertThat(response.tier()).isEqualTo(tier);
        assertThat(response.division()).isEqualTo(division);
        assertThat(response.floor()).isEqualByComparingTo(floor);
    }

    /** 최하한(0)은 그 아래가 없으므로 제외한다. */
    static Stream<Arguments> everyFloorExceptTheLowest() {
        List<Arguments> arguments = new ArrayList<>();
        for (int i = 1; i < EXPECTED_CUTS.size(); i++) {
            ExpectedCut below = EXPECTED_CUTS.get(i - 1);
            arguments.add(Arguments.of(
                    EXPECTED_CUTS.get(i).floor().subtract(new BigDecimal("0.1")),
                    below.tier(), below.division()));
        }
        return arguments.stream();
    }

    @ParameterizedTest(name = "{0} -> {1} {2}")
    @MethodSource("everyFloorExceptTheLowest")
    @DisplayName("하한보다 0.1 낮은 레이팅은 바로 아래 디비전에 남는다")
    void shouldResolvePreviousDivision_whenRatingIsJustBelowAFloor(BigDecimal rating, Tier tier, Integer division) {
        // given
        // when
        TierRank response = tierResolver.resolve(rating, SAMPLED);

        // then
        assertThat(response.tier()).isEqualTo(tier);
        assertThat(response.division()).isEqualTo(division);
    }

    @Test
    @DisplayName("199.9 는 브론즈 I 이고 200.0 은 실버 III 다")
    void shouldSplitBronzeAndSilver_whenRatingCrossesTwoHundred() {
        // given
        BigDecimal justBelow = new BigDecimal("199.9");
        BigDecimal atFloor = new BigDecimal("200.0");

        // when
        TierRank below = tierResolver.resolve(justBelow, SAMPLED);
        TierRank at = tierResolver.resolve(atFloor, SAMPLED);

        // then
        assertThat(below.tier()).isEqualTo(Tier.BRONZE);
        assertThat(below.division()).isEqualTo(1);
        assertThat(at.tier()).isEqualTo(Tier.SILVER);
        assertThat(at.division()).isEqualTo(3);
    }

    @Test
    @DisplayName("10999.9 는 루비 I 이고 11000 부터 마스터다")
    void shouldSplitRubyAndMaster_whenRatingCrossesElevenThousand() {
        // given
        BigDecimal justBelow = new BigDecimal("10999.9");
        BigDecimal atFloor = new BigDecimal("11000");

        // when
        TierRank below = tierResolver.resolve(justBelow, SAMPLED);
        TierRank at = tierResolver.resolve(atFloor, SAMPLED);

        // then
        assertThat(below.tier()).isEqualTo(Tier.RUBY);
        assertThat(below.division()).isEqualTo(1);
        assertThat(at.tier()).isEqualTo(Tier.MASTER);
        assertThat(at.division()).isNull();
    }

    @Test
    @DisplayName("마스터는 다음 디비전이 없어 nextFloor 와 pointsToNext 가 비어 있다")
    void shouldLeaveNextEmpty_whenTierIsMaster() {
        // given
        BigDecimal rating = new BigDecimal("13412.0");

        // when
        TierRank response = tierResolver.resolve(rating, SAMPLED);

        // then
        assertThat(response.tier()).isEqualTo(Tier.MASTER);
        assertThat(response.division()).isNull();
        assertThat(response.nextFloor()).isNull();
        assertThat(response.pointsToNext()).isNull();
        assertThat(response.floor()).isEqualByComparingTo("11000");
    }

    @Test
    @DisplayName("pointsToNext 는 다음 디비전 하한에서 현재 레이팅을 뺀 값이다")
    void shouldReportRemainingPoints_whenNextDivisionExists() {
        // given
        BigDecimal rating = new BigDecimal("199.9");

        // when
        TierRank response = tierResolver.resolve(rating, SAMPLED);

        // then
        assertThat(response.nextFloor()).isEqualByComparingTo("200");
        assertThat(response.pointsToNext()).isEqualByComparingTo("0.1");
    }

    @Test
    @DisplayName("표본이 없으면 티어가 없다")
    void shouldReturnNull_whenSampleCountIsZero() {
        // given
        BigDecimal rating = new BigDecimal("428.6");

        // when
        TierRank response = tierResolver.resolve(rating, 0);

        // then
        assertThat(response).isNull();
    }

    @Test
    @DisplayName("레이팅이 산출되지 않았으면 티어가 없다")
    void shouldReturnNull_whenRatingScoreIsNull() {
        // given
        // when
        TierRank response = tierResolver.resolve(null, SAMPLED);

        // then
        assertThat(response).isNull();
    }

    static Stream<Arguments> tierBandBoundaries() {
        return Stream.of(
                Arguments.of("0", Tier.BRONZE, null, "200"),
                Arguments.of("199.9", Tier.BRONZE, null, "200"),
                Arguments.of("200", Tier.SILVER, "200", "600"),
                Arguments.of("460", Tier.SILVER, "200", "600"),
                Arguments.of("599.9", Tier.SILVER, "200", "600"),
                Arguments.of("600", Tier.GOLD, "600", "1500"),
                Arguments.of("10999.9", Tier.RUBY, "7000", "11000"),
                Arguments.of("11000", Tier.MASTER, "11000", null)
        );
    }

    @ParameterizedTest(name = "{0} -> {1} [{2}, {3})")
    @MethodSource("tierBandBoundaries")
    @DisplayName("같은 랭크대 구간은 디비전과 무관하게 티어의 첫 하한부터 다음 티어 하한 전까지다")
    void shouldResolveDivisionAgnosticBand_whenRatingOnBoundary(String rating, Tier tier, String floor,
            String nextTierFloor) {
        // given
        BigDecimal ratingScore = new BigDecimal(rating);

        // when
        TierBand band = tierResolver.tierBandOf(ratingScore);

        // then
        assertThat(band.tier()).isEqualTo(tier);
        assertThat(band.floor()).isEqualTo(floor == null ? null : new BigDecimal(floor));
        assertThat(band.nextTierFloor()).isEqualTo(nextTierFloor == null ? null : new BigDecimal(nextTierFloor));
    }
}
