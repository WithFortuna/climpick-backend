package com.limbing.limbing.rank.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.user.Tier;

/**
 * AC-T3. 어긋난 컷 표는 조용히 잘못된 티어를 내리는 대신 기동을 실패시킨다.
 *
 * <p>단언 대상은 "생성자가 던진다" 가 아니라 "컨텍스트가 시작되지 않는다" 다. 감싸는 예외 타입은
 * 부트 버전에 따라 달라지므로 근본 원인만 본다.
 */
@DisplayName("ProfileTierProperties 바인딩 검증")
class ProfileTierPropertiesTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(TierConfig.class);

    private static final String[] VALID_CUTS = cuts(
            "BRONZE:0,70,140",
            "SILVER:200,330,460",
            "GOLD:600,900,1200",
            "EMERALD:1500,2150,2800",
            "DIAMOND:3500,4650,5800",
            "RUBY:7000,8300,9600",
            "MASTER:11000");

    /** "TIER:하한,하한,..." 을 limbing.profile.tier.cuts[i] 프로퍼티로 펼친다. */
    private static String[] cuts(String... declarations) {
        List<String> properties = new ArrayList<>();
        for (int i = 0; i < declarations.length; i++) {
            String[] parts = declarations[i].split(":");
            properties.add("limbing.profile.tier.cuts[%d].tier=%s".formatted(i, parts[0]));
            String[] floors = parts[1].split(",");
            for (int j = 0; j < floors.length; j++) {
                properties.add("limbing.profile.tier.cuts[%d].divisions[%d]=%s".formatted(i, j, floors[j]));
            }
        }
        return properties.toArray(String[]::new);
    }

    @Test
    @DisplayName("컷 표가 올바르면 TierResolver 빈이 만들어진다")
    void shouldCreateResolver_whenCutsAreValid() {
        // given
        // when
        contextRunner.withPropertyValues(VALID_CUTS)
                // then
                .run(context -> assertThat(context).hasNotFailed().hasSingleBean(TierResolver.class));
    }

    @Test
    @DisplayName("하한이 역전되면 기동에 실패한다")
    void shouldFailStartup_whenFloorsDescend() {
        // given
        String[] descending = cuts(
                "BRONZE:0,70,140",
                "SILVER:200,330,460",
                "GOLD:600,900,1200",
                "EMERALD:1500,2150,2800",
                "DIAMOND:3500,4650,5800",
                "RUBY:7000,8300,9600",
                "MASTER:9000");

        // when
        contextRunner.withPropertyValues(descending)
                // then
                .run(context -> assertStartupFailedBecause(context.getStartupFailure(), "strictly ascend"));
    }

    @Test
    @DisplayName("티어가 빠지면 기동에 실패한다")
    void shouldFailStartup_whenATierIsMissing() {
        // given
        String[] withoutGold = cuts(
                "BRONZE:0,70,140",
                "SILVER:200,330,460",
                "EMERALD:1500,2150,2800",
                "DIAMOND:3500,4650,5800",
                "RUBY:7000,8300,9600",
                "MASTER:11000");

        // when
        contextRunner.withPropertyValues(withoutGold)
                // then
                .run(context -> assertStartupFailedBecause(context.getStartupFailure(), "missing tiers"));
    }

    @Test
    @DisplayName("마스터에 디비전이 여러 개면 기동에 실패한다")
    void shouldFailStartup_whenMasterHasMultipleDivisions() {
        // given
        String[] masterWithDivisions = cuts(
                "BRONZE:0,70,140",
                "SILVER:200,330,460",
                "GOLD:600,900,1200",
                "EMERALD:1500,2150,2800",
                "DIAMOND:3500,4650,5800",
                "RUBY:7000,8300,9600",
                "MASTER:11000,13000,15000");

        // when
        contextRunner.withPropertyValues(masterWithDivisions)
                // then
                .run(context -> assertStartupFailedBecause(context.getStartupFailure(), "exactly 1 division"));
    }

    @Test
    @DisplayName("번들된 config/profile.yml 의 컷이 스펙 D3 표와 정확히 같다")
    void shouldMatchSpecTable_whenBindingBundledProfileYaml() throws Exception {
        // given
        MutablePropertySources propertySources = new MutablePropertySources();
        List<PropertySource<?>> loaded =
                new YamlPropertySourceLoader().load("profile", new ClassPathResource("config/profile.yml"));
        loaded.forEach(propertySources::addLast);

        // when
        ProfileTierProperties properties = new Binder(ConfigurationPropertySources.from(propertySources))
                .bind("limbing.profile.tier", ProfileTierProperties.class)
                .orElseThrow(() -> new AssertionError("config/profile.yml 에 limbing.profile.tier 가 없다"));

        // then
        assertThat(properties.toCuts())
                .extracting(TierResolver.TierCut::tier, TierResolver.TierCut::division,
                        cut -> plain(cut.floor()))
                .containsExactly(
                        tuple(Tier.BRONZE, 3, "0"),
                        tuple(Tier.BRONZE, 2, "70"),
                        tuple(Tier.BRONZE, 1, "140"),
                        tuple(Tier.SILVER, 3, "200"),
                        tuple(Tier.SILVER, 2, "330"),
                        tuple(Tier.SILVER, 1, "460"),
                        tuple(Tier.GOLD, 3, "600"),
                        tuple(Tier.GOLD, 2, "900"),
                        tuple(Tier.GOLD, 1, "1200"),
                        tuple(Tier.EMERALD, 3, "1500"),
                        tuple(Tier.EMERALD, 2, "2150"),
                        tuple(Tier.EMERALD, 1, "2800"),
                        tuple(Tier.DIAMOND, 3, "3500"),
                        tuple(Tier.DIAMOND, 2, "4650"),
                        tuple(Tier.DIAMOND, 1, "5800"),
                        tuple(Tier.RUBY, 3, "7000"),
                        tuple(Tier.RUBY, 2, "8300"),
                        tuple(Tier.RUBY, 1, "9600"),
                        tuple(Tier.MASTER, null, "11000"));
    }

    /** 표기 차이(11000 vs 11000.0)로 실패하지 않도록 값만 비교한다. */
    private static String plain(BigDecimal floor) {
        return floor.stripTrailingZeros().toPlainString();
    }

    private void assertStartupFailedBecause(Throwable startupFailure, String reason) {
        assertThat(startupFailure).as("컨텍스트가 시작되지 않아야 한다").isNotNull();
        assertThat(NestedExceptionUtils.getMostSpecificCause(startupFailure))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(reason);
    }
}
