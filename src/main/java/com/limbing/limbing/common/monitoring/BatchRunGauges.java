package com.limbing.limbing.common.monitoring;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * 주기 배치의 건강 상태 게이지 묶음 — 마지막 완주 시각(심장박동)·소요시간·실행별 카운트.
 *
 * <p>배치의 최우선 감시 대상은 "조용히 안 도는 것"이다. 실패는 로그·결과 게이지에 증거를 남기지만
 * 미실행은 아무것도 남기지 않으므로, 완주 시각을 게이지로 노출해 {@code time() - last_success} 로
 * 알림을 건다. 등록되는 이름(프리픽스가 {@code user.purge.finalize} 인 경우):
 * <ul>
 *   <li>{@code user.purge.finalize.last.success.timestamp.seconds} — 마지막 완주 시각(epoch)</li>
 *   <li>{@code user.purge.finalize.last.duration.seconds} — 마지막 완주 소요</li>
 *   <li>{@code user.purge.finalize.last.<count>} — {@link Builder#count(String)} 로 선언한 카운트</li>
 * </ul>
 *
 * <p>사용 규약:
 * <pre>{@code
 * // 생성자에서 — 선언과 동시에 게이지 등록
 * this.gauges = BatchRunGauges.builder(registry, "user.purge.finalize")
 *         .count("targets").count("finalized").count("failed")
 *         .build();
 *
 * // 배치 본문에서
 * BatchRunGauges.Run run = gauges.start();
 * ... 본업 (항목별 실패 격리는 호출자 소관) ...
 * run.count("targets", n).count("finalized", f).count("failed", e).complete();
 * }</pre>
 *
 * <p>설계 제약:
 * <ul>
 *   <li>{@link Run#complete()} 만이 게이지를 갱신한다 — 예외로 중간 이탈하면 심장박동이 갱신되지
 *       않아 "완주 시에만 성공" 규약이 구조적으로 지켜진다. 개별 항목 실패는 완주를 막지 말고
 *       {@code failed} 류 카운트로 집계하라.</li>
 *   <li>소요시간은 밀리초로 보관하고 노출 시 초로 환산한다 — 1초 미만 사이클도 0이 아닌 실제 값이
 *       보이게 (Prometheus 시간 기본 단위는 초, 정밀도는 보관 형식의 문제).</li>
 *   <li>이 인스턴스는 반드시 필드로 강참조를 유지하라 — Micrometer 게이지는 값 홀더를 약참조로
 *       잡아서, 인스턴스가 GC 되면 게이지가 NaN 이 된다.</li>
 * </ul>
 */
public final class BatchRunGauges {

    private final AtomicLong lastSuccessEpochSeconds = new AtomicLong(0);
    private final AtomicLong lastDurationMillis = new AtomicLong(0);
    private final Map<String, AtomicLong> counts = new LinkedHashMap<>();

    private BatchRunGauges(MeterRegistry registry, String prefix, Set<String> countNames) {
        registry.gauge(prefix + ".last.success.timestamp.seconds", lastSuccessEpochSeconds);
        registry.gauge(prefix + ".last.duration.seconds", lastDurationMillis, v -> v.get() / 1000.0);
        for (String name : countNames) {
            AtomicLong holder = new AtomicLong(0);
            counts.put(name, holder);
            registry.gauge(prefix + ".last." + name, holder);
        }
    }

    public static Builder builder(MeterRegistry registry, String prefix) {
        return new Builder(registry, prefix);
    }

    /** 새 실행을 시작한다(시작 시각 캡처). 게이지는 {@link Run#complete()} 전까지 변하지 않는다. */
    public Run start() {
        return new Run(System.nanoTime());
    }

    public static final class Builder {

        private final MeterRegistry registry;
        private final String prefix;
        private final Set<String> countNames = new LinkedHashSet<>();

        private Builder(MeterRegistry registry, String prefix) {
            this.registry = registry;
            this.prefix = prefix;
        }

        public Builder count(String name) {
            countNames.add(name);
            return this;
        }

        public BatchRunGauges build() {
            return new BatchRunGauges(registry, prefix, countNames);
        }
    }

    public final class Run {

        private final long startNanos;
        private final Map<String, Long> staged = new LinkedHashMap<>();

        private Run(long startNanos) {
            this.startNanos = startNanos;
        }

        /** 카운트를 스테이징한다 — {@link #complete()} 전에는 게이지에 반영되지 않는다. */
        public Run count(String name, long value) {
            if (!counts.containsKey(name)) {
                throw new IllegalArgumentException(
                        "선언되지 않은 카운트: " + name + " (선언된 카운트: " + counts.keySet() + ")");
            }
            staged.put(name, value);
            return this;
        }

        /**
         * 완주를 기록한다 — 스테이징된 카운트·소요·성공 시각을 일괄 반영한다.
         * 선언된 카운트를 하나라도 빠뜨리면 예외를 던진다(이전 실행 값이 남아 거짓말하는 것을 방지).
         */
        public void complete() {
            if (!staged.keySet().equals(counts.keySet())) {
                Set<String> missing = new LinkedHashSet<>(counts.keySet());
                missing.removeAll(staged.keySet());
                throw new IllegalStateException("스테이징되지 않은 카운트: " + missing);
            }
            staged.forEach((name, value) -> counts.get(name).set(value));
            lastDurationMillis.set(Duration.ofNanos(System.nanoTime() - startNanos).toMillis());
            lastSuccessEpochSeconds.set(Instant.now().getEpochSecond());
        }
    }
}
