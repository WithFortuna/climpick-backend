package com.limbing.limbing.common.monitoring;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * 한 작업을 단계별로 쪼개 소요 시간과 스레드 할당량을 누적하는 계측기.
 *
 * <pre>{@code
 * StageMetrics stages = StageMetrics.of("parse", "gym.upsert", "blog.upsert");
 * try (StageMetrics.Scope ignored = stages.start("parse")) { ... }
 * stages.millis("parse"); stages.allocatedBytes("parse");
 * }</pre>
 *
 * <p>같은 단계가 여러 번(청크마다) 열리면 합산한다. 여러 스레드가 동시에 같은 단계를 열어도 된다 — 할당량은
 * 각 스레드가 자기 몫을 재서 더하므로 병렬 처리에서도 총량이 맞는다. 한 스레드가 단계를 중첩해 열면 안쪽 비용이
 * 바깥쪽에도 잡힌다 — "봉투" 단계(예: 청크 전체)를 일부러 둘 때만 그렇게 쓰고, 합산할 단계끼리는 겹치지 않게 한다.
 *
 * <p>할당량은 {@link MemoryProbe} 와 같은 HotSpot 확장을 쓴다. 지원하지 않는 JVM 에서는 0 으로 누적된다.
 */
public final class StageMetrics {

    private static final com.sun.management.ThreadMXBean ALLOCATION_BEAN = resolveAllocationBean();

    private final List<String> stageNames;
    private final Map<String, LongAdder> nanos = new ConcurrentHashMap<>();
    private final Map<String, LongAdder> allocated = new ConcurrentHashMap<>();
    private final Map<String, LongAdder> counts = new ConcurrentHashMap<>();

    private StageMetrics(List<String> stageNames) {
        this.stageNames = stageNames;
        for (String name : stageNames) {
            nanos.put(name, new LongAdder());
            allocated.put(name, new LongAdder());
            counts.put(name, new LongAdder());
        }
    }

    public static StageMetrics of(String... stageNames) {
        return new StageMetrics(List.of(stageNames));
    }

    public List<String> stageNames() {
        return stageNames;
    }

    /** 단계를 연다. try-with-resources 로 닫는 시점에 이 스레드의 소요·할당이 누적된다. */
    public Scope start(String stage) {
        requireDeclared(stage);
        return new Scope(stage, System.nanoTime(), currentThreadAllocated());
    }

    public long millis(String stage) {
        requireDeclared(stage);
        return nanos.get(stage).sum() / 1_000_000L;
    }

    public long allocatedBytes(String stage) {
        requireDeclared(stage);
        return allocated.get(stage).sum();
    }

    public long count(String stage) {
        requireDeclared(stage);
        return counts.get(stage).sum();
    }

    /** 로그 한 줄용 요약: {@code stage=ms/MB(n)} 나열. */
    public String summary() {
        Map<String, String> parts = new LinkedHashMap<>();
        for (String name : stageNames) {
            parts.put(name, millis(name) + "ms/" + (allocatedBytes(name) / (1024 * 1024)) + "MB(" + count(name) + ")");
        }
        return parts.toString();
    }

    private void requireDeclared(String stage) {
        if (!nanos.containsKey(stage)) {
            throw new IllegalArgumentException("선언되지 않은 단계: " + stage + " (선언된 단계: " + stageNames + ")");
        }
    }

    private static long currentThreadAllocated() {
        return ALLOCATION_BEAN == null ? 0L : ALLOCATION_BEAN.getCurrentThreadAllocatedBytes();
    }

    private static com.sun.management.ThreadMXBean resolveAllocationBean() {
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        if (bean instanceof com.sun.management.ThreadMXBean hotspotBean
                && hotspotBean.isThreadAllocatedMemorySupported()
                && hotspotBean.isThreadAllocatedMemoryEnabled()) {
            return hotspotBean;
        }
        return null;
    }

    public final class Scope implements AutoCloseable {

        private final String stage;
        private final long startNanos;
        private final long startAllocated;

        private Scope(String stage, long startNanos, long startAllocated) {
            this.stage = stage;
            this.startNanos = startNanos;
            this.startAllocated = startAllocated;
        }

        @Override
        public void close() {
            nanos.get(stage).add(System.nanoTime() - startNanos);
            allocated.get(stage).add(Math.max(0L, currentThreadAllocated() - startAllocated));
            counts.get(stage).increment();
        }
    }
}
