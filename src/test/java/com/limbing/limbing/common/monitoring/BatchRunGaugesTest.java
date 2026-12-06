package com.limbing.limbing.common.monitoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@DisplayName("배치 게이지 헬퍼")
class BatchRunGaugesTest {

    @Test
    @DisplayName("기존 레이팅·파기 스케줄러가 쓰던 게이지 이름을 글자 단위로 동일하게 등록한다")
    void shouldRegisterExactLegacyGaugeNames_whenBuiltWithLegacyPrefixes() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        // 대시보드·알림이 의존하는 이름들 — 리팩토링으로 바뀌면 안 된다.
        BatchRunGauges.builder(registry, "rating.stale.refresh").count("targets").count("failed").build();
        BatchRunGauges.builder(registry, "user.purge.finalize")
                .count("targets").count("finalized").count("failed").build();
        BatchRunGauges.builder(registry, "user.purge.publish").count("batch.size").count("failed").build();
        BatchRunGauges.builder(registry, "user.purge.claim").count("claimed").build();

        assertThat(registry.getMeters()).extracting(m -> m.getId().getName()).contains(
                "rating.stale.refresh.last.success.timestamp.seconds",
                "rating.stale.refresh.last.targets",
                "rating.stale.refresh.last.failed",
                "rating.stale.refresh.last.duration.seconds",
                "user.purge.finalize.last.success.timestamp.seconds",
                "user.purge.finalize.last.targets",
                "user.purge.finalize.last.finalized",
                "user.purge.finalize.last.failed",
                "user.purge.finalize.last.duration.seconds",
                "user.purge.publish.last.success.timestamp.seconds",
                "user.purge.publish.last.batch.size",
                "user.purge.publish.last.failed",
                "user.purge.publish.last.duration.seconds",
                "user.purge.claim.last.success.timestamp.seconds",
                "user.purge.claim.last.claimed",
                "user.purge.claim.last.duration.seconds");
    }

    @Test
    @DisplayName("complete 시 카운트·소요·성공 시각이 일괄 반영된다")
    void shouldApplyStagedValues_whenCompleted() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BatchRunGauges gauges = BatchRunGauges.builder(registry, "batch").count("done").build();

        gauges.start().count("done", 7).complete();

        assertThat(gaugeValue(registry, "batch.last.done")).isEqualTo(7.0);
        assertThat(gaugeValue(registry, "batch.last.success.timestamp.seconds")).isGreaterThan(0.0);
        assertThat(gaugeValue(registry, "batch.last.duration.seconds")).isGreaterThanOrEqualTo(0.0);
    }

    @Test
    @DisplayName("complete 전에는 게이지가 변하지 않는다 — 완주 시에만 성공 규약")
    void shouldNotTouchGauges_whenRunIsNotCompleted() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BatchRunGauges gauges = BatchRunGauges.builder(registry, "batch").count("done").build();

        gauges.start().count("done", 7); // complete 없이 중단(예외 이탈 상황)

        assertThat(gaugeValue(registry, "batch.last.done")).isZero();
        assertThat(gaugeValue(registry, "batch.last.success.timestamp.seconds")).isZero();
    }

    @Test
    @DisplayName("선언되지 않은 카운트 이름을 쓰면 즉시 예외를 던진다")
    void shouldThrow_whenCountNameIsNotDeclared() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BatchRunGauges gauges = BatchRunGauges.builder(registry, "batch").count("done").build();

        assertThatThrownBy(() -> gauges.start().count("oops", 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("선언된 카운트를 빠뜨리고 complete 하면 예외를 던진다 — 이전 실행 값 잔존 방지")
    void shouldThrow_whenDeclaredCountIsMissingAtComplete() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BatchRunGauges gauges = BatchRunGauges.builder(registry, "batch")
                .count("done").count("failed").build();

        assertThatThrownBy(() -> gauges.start().count("done", 1).complete())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("failed");
    }

    private double gaugeValue(SimpleMeterRegistry registry, String name) {
        Gauge gauge = registry.find(name).gauge();
        assertThat(gauge).isNotNull();
        return gauge.value();
    }
}
