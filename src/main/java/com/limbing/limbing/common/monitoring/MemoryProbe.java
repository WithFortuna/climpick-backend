package com.limbing.limbing.common.monitoring;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.ThreadMXBean;

import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 한 작업이 쓴 메모리를 재는 프로브 — 시작 시점을 캡처하고 델타를 돌려준다.
 *
 * <p>두 값은 서로 다른 질문에 답한다:
 * <ul>
 *   <li>{@link #allocatedBytes()} — 이 스레드가 누적 할당한 바이트. GC 타이밍과 무관해 "이 작업의 메모리
 *       비용"을 재현 가능하게 답한다. 회수된 임시 객체도 포함하므로 순간 점유량보다 크다.</li>
 *   <li>{@link #heapUsedDelta()} — 힙 used 의 시작·종료 <b>두 점</b> 차이. 중간에 GC 가 돌면 음수가 될 수
 *       있고 피크도 아니다 — 작업이 끝난 뒤 힙에 남은 양을 가늠하는 참고값이다.</li>
 * </ul>
 *
 * <p>제약: 스레드 할당량은 스레드별 누적값이라 {@link #start()} 부터 측정까지 <b>같은 스레드</b>여야 한다.
 * 측정이 불가능한 JVM(HotSpot 확장 미제공, 또는 스레드 할당 측정 비활성)에서는 {@code allocatedBytes()}
 * 가 -1 을 돌려준다 — 0 은 "할당이 없었다"는 뜻이므로 미지원과 섞지 않는다.
 */
@Slf4j
public final class MemoryProbe {

    private static final long UNSUPPORTED = -1L;

    private static final com.sun.management.ThreadMXBean ALLOCATION_BEAN = resolveAllocationBean();
    private static final MemoryMXBean MEMORY_BEAN = ManagementFactory.getMemoryMXBean();

    private final long allocatedBytesAtStart;
    private final long heapUsedAtStart;

    private MemoryProbe(long allocatedBytesAtStart, long heapUsedAtStart) {
        this.allocatedBytesAtStart = allocatedBytesAtStart;
        this.heapUsedAtStart = heapUsedAtStart;
    }

    /** 재려는 작업 <b>직전</b>에 호출한다 — 이 시점 이후의 할당만 델타에 잡힌다. */
    public static MemoryProbe start() {
        return new MemoryProbe(currentAllocatedBytes(), currentHeapUsed());
    }

    /** start 이후 이 스레드가 할당한 바이트. 측정 불가 JVM 이면 -1. */
    public long allocatedBytes() {
        long now = currentAllocatedBytes();
        if (now == UNSUPPORTED || allocatedBytesAtStart == UNSUPPORTED) {
            return UNSUPPORTED;
        }
        return now - allocatedBytesAtStart;
    }

    /** start 이후 힙 used 의 증가분. 중간 GC 회수량이 더 크면 음수다. */
    public long heapUsedDelta() {
        return currentHeapUsed() - heapUsedAtStart;
    }

    private static long currentAllocatedBytes() {
        return ALLOCATION_BEAN == null ? UNSUPPORTED : ALLOCATION_BEAN.getCurrentThreadAllocatedBytes();
    }

    private static long currentHeapUsed() {
        return MEMORY_BEAN.getHeapMemoryUsage().getUsed();
    }

    private static com.sun.management.ThreadMXBean resolveAllocationBean() {
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        // HotSpot 확장이라 표준 인터페이스에 없다. 비활성 상태를 켜지는 않는다 — JVM 전역 설정이라서.
        if (bean instanceof com.sun.management.ThreadMXBean hotspotBean
                && hotspotBean.isThreadAllocatedMemorySupported()
                && hotspotBean.isThreadAllocatedMemoryEnabled()) {
            return hotspotBean;
        }
        log.warn("[memory-probe] 스레드 할당량 측정을 쓸 수 없다. allocated 계열 메트릭은 -1 로 노출된다.");
        return null;
    }
}
