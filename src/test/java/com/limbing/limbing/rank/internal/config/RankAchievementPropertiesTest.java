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
import org.springframework.mock.env.MockPropertySource;

/** 운영 설정(config/rank.yml)의 성취 설정이 바인딩되는지와, 어긋난 값이 기동을 막는지 본다 (RANK-008 AC12). */
@DisplayName("랭크 성취 설정 바인딩·검증 단위 테스트")
class RankAchievementPropertiesTest {

    private static final String PREFIX = "limbing.rank.achievement";

    @Test
    @DisplayName("rank.yml 의 성취 설정이 기본값대로 바인딩된다")
    void shouldBindDefaults_whenRankYmlLoaded() throws IOException {
        // when
        RankAchievementProperties properties = rankYmlBinder().bind(PREFIX, RankAchievementProperties.class).get();

        // then
        assertThat(properties.leaderboardBands()).containsExactly(1, 3, 10, 50, 100);
        assertThat(properties.maxLeaderboardBand()).isEqualTo(100);
        assertThat(properties.segmentMinPopulation()).isZero();
        assertThat(properties.notifyEnabled()).isTrue();
        assertThat(properties.executorQueueCapacity()).isEqualTo(500);
        assertThat(properties.evaluationTimeoutSeconds()).isEqualTo(5);
    }

    @Test
    @DisplayName("설정이 없어도 코드 기본값으로 바인딩된다")
    void shouldBindCodeDefaults_whenNothingConfigured() {
        // given
        Binder binder = binderOf(new MockPropertySource());

        // when
        RankAchievementProperties properties = binder.bindOrCreate(PREFIX, RankAchievementProperties.class);

        // then
        assertThat(properties.leaderboardBands()).containsExactly(1, 3, 10, 50, 100);
        assertThat(properties.segmentMinPopulation()).isZero();
        assertThat(properties.notifyEnabled()).isTrue();
        assertThat(properties.executorQueueCapacity()).isEqualTo(500);
        assertThat(properties.evaluationTimeoutSeconds()).isEqualTo(5);
    }

    @Test
    @DisplayName("구간 목록이 비어 있으면 기동을 막는다")
    void shouldReject_whenBandsEmpty() {
        // when & then
        assertThatThrownBy(() -> properties(List.of(), 0, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be empty");
    }

    @Test
    @DisplayName("구간 목록이 없으면 기동을 막는다")
    void shouldReject_whenBandsNull() {
        // when & then
        assertThatThrownBy(() -> properties(null, 0, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be empty");
    }

    @Test
    @DisplayName("구간이 내림차순이면 기동을 막는다")
    void shouldReject_whenBandsDescending() {
        // when & then
        assertThatThrownBy(() -> properties(List.of(100, 50, 10), 0, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("strictly ascend");
    }

    @Test
    @DisplayName("구간이 중복되면 기동을 막는다")
    void shouldReject_whenBandsDuplicated() {
        // when & then
        assertThatThrownBy(() -> properties(List.of(1, 3, 3, 10), 0, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("strictly ascend");
    }

    @Test
    @DisplayName("구간에 0 이하 값이 있으면 기동을 막는다")
    void shouldReject_whenBandNotPositive() {
        // when & then
        assertThatThrownBy(() -> properties(List.of(0, 3, 10), 0, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be positive");
    }

    @Test
    @DisplayName("세그먼트 최소 모집단이 음수면 기동을 막는다")
    void shouldReject_whenSegmentMinPopulationNegative() {
        // when & then
        assertThatThrownBy(() -> properties(List.of(1, 3), -1, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("segment-min-population");
    }

    @Test
    @DisplayName("평가 timeout 이 1초 미만이면 기동을 막는다")
    void shouldReject_whenEvaluationTimeoutBelowOneSecond() {
        // when & then
        assertThatThrownBy(() -> properties(List.of(1, 3), 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("evaluation-timeout-seconds");
    }

    @Test
    @DisplayName("바인딩 단계에서 내림차순 구간을 만나면 바인딩이 실패한다")
    void shouldFailBinding_whenConfiguredBandsDescending() {
        // given
        Binder binder = binderOf(new MockPropertySource()
                .withProperty(PREFIX + ".leaderboard-bands", "100,10,1"));

        // when & then
        assertThatThrownBy(() -> binder.bind(PREFIX, RankAchievementProperties.class))
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .rootCause()
                .hasMessageContaining("strictly ascend");
    }

    private static RankAchievementProperties properties(List<Integer> bands, int minPopulation, int timeoutSeconds) {
        return new RankAchievementProperties(bands, minPopulation, true, 500, timeoutSeconds);
    }

    private static Binder rankYmlBinder() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("rank", new ClassPathResource("config/rank.yml"));
        StandardEnvironment environment = new StandardEnvironment();
        sources.forEach(source -> environment.getPropertySources().addLast(source));
        return Binder.get(environment);
    }

    private static Binder binderOf(PropertySource<?> source) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(source);
        return Binder.get(environment);
    }
}
