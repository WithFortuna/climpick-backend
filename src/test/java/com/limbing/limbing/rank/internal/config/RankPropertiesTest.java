package com.limbing.limbing.rank.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import com.limbing.limbing.rank.internal.config.LookbackBandProperties.Axis;
import com.limbing.limbing.rank.internal.config.LookbackBandProperties.Band;
import com.limbing.limbing.rank.internal.config.LookbackBandProperties.GenderOption;
import com.limbing.limbing.rank.internal.config.PacePusherProperties.Curve;
import com.limbing.limbing.user.IntRange;

/** 운영 설정 파일(config/rank.yml)이 그대로 바인딩되는지와, 어긋난 설정이 기동을 막는지 본다. */
@DisplayName("랭크 설정 바인딩·검증 단위 테스트")
class RankPropertiesTest {

    @Test
    @DisplayName("rank.yml 의 Pace Pusher 계수가 바인딩된다")
    void shouldBindPacePusher_whenRankYmlLoaded() throws IOException {
        // when
        PacePusherProperties properties = binder()
                .bind("limbing.rank.segment.pace-pusher", PacePusherProperties.class).get();

        // then
        assertThat(properties.monthly()).isEqualTo(new Curve(91.21, 4.4));
        assertThat(properties.yearly()).isEqualTo(new Curve(1094.52, 52.8));
        assertThat(properties.completionPoint()).isEqualTo(10);
    }

    @Test
    @DisplayName("rank.yml 의 톺아보기 구간이 명세의 경계대로 바인딩된다")
    void shouldBindLookbackBands_whenRankYmlLoaded() throws IOException {
        // when
        LookbackBandProperties properties = binder()
                .bind("limbing.rank.lookback.bands", LookbackBandProperties.class).get();

        // then
        assertThat(properties.gender()).extracting(GenderOption::code).containsExactly("MALE", "FEMALE");
        assertThat(properties.findBand(Axis.AGE, "AGE_TEEN").map(Band::toRange)).contains(new IntRange(null, 19));
        assertThat(properties.findBand(Axis.AGE, "AGE_50S_PLUS").map(Band::toRange)).contains(new IntRange(50, null));
        assertThat(properties.findBand(Axis.WEIGHT, "WEIGHT_66_75").map(Band::toRange))
                .contains(new IntRange(66, 75));
        assertThat(properties.findBand(Axis.HEIGHT, "HEIGHT_176_185").map(Band::toRange))
                .contains(new IntRange(176, 185));
        assertThat(properties.bandsOf(Axis.REACH)).extracting(Band::code)
                .containsExactly("REACH_MINUS", "REACH_ZERO", "REACH_PLUS");
        assertThat(properties.findBand(Axis.REACH, "REACH_ZERO").map(Band::toRange)).contains(new IntRange(-2, 2));
        assertThat(properties.bandsOf(Axis.AGE)).extracting(Band::label).doesNotContainNull();
        assertThat(properties.findBand(Axis.AGE, "UNKNOWN")).isEmpty();
    }

    @Test
    @DisplayName("구간이 겹치면 기동을 막는다")
    void shouldRejectBands_whenOverlapping() {
        // given
        List<Band> overlapping = List.of(band("A", null, 20), band("B", 20, null));

        // when & then
        assertThatThrownBy(() -> bands(overlapping))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must start right after");
    }

    @Test
    @DisplayName("구간 사이에 빈틈이 있으면 기동을 막는다")
    void shouldRejectBands_whenGapExists() {
        // given
        List<Band> gapped = List.of(band("A", null, 19), band("B", 21, null));

        // when & then
        assertThatThrownBy(() -> bands(gapped)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("가운데 구간이 열려 있으면 기동을 막는다")
    void shouldRejectBands_whenMiddleBandOpen() {
        // given
        List<Band> openMiddle = List.of(band("A", null, 19), band("B", 20, null), band("C", 30, null));

        // when & then
        assertThatThrownBy(() -> bands(openMiddle))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("only the last band");
    }

    @Test
    @DisplayName("구간 목록이 빠지거나 코드가 중복되면 기동을 막는다")
    void shouldRejectBands_whenMissingOrDuplicated() {
        // when & then
        assertThatThrownBy(() -> bands(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bands(List.of(band("A", null, 19), band("A", 20, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("twice");
        assertThatThrownBy(() -> new LookbackBandProperties(List.of(), valid(), valid(), valid(), valid()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Pace Pusher 계수가 0 이하이면 기동을 막는다")
    void shouldRejectPacePusher_whenCoefficientNotPositive() {
        // when & then
        assertThatThrownBy(() -> new Curve(0, 4.4)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Curve(91.2, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PacePusherProperties(null, new Curve(1, 1), 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PacePusherProperties(new Curve(1, 1), new Curve(1, 1), -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Binder binder() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("rank", new ClassPathResource("config/rank.yml"));
        StandardEnvironment environment = new StandardEnvironment();
        sources.forEach(source -> environment.getPropertySources().addLast(source));
        return Binder.get(environment);
    }

    private static LookbackBandProperties bands(List<Band> ageBands) {
        return new LookbackBandProperties(
                List.of(new GenderOption("MALE", "남자")), ageBands, valid(), valid(), valid());
    }

    private static List<Band> valid() {
        return List.of(band("LOW", null, 10), band("HIGH", 11, null));
    }

    private static Band band(String code, Integer min, Integer max) {
        return new Band(code, code + " 라벨", min, max);
    }
}
