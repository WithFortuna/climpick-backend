package com.limbing.limbing.common.monitoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 프로브가 "start 이후 이 스레드가 쓴 메모리"를 재는지 검증한다.
 *
 * <p>힙 델타는 GC 타이밍에 따라 음수까지 나올 수 있어 값의 방향을 단언하지 않는다 — 대신 회수되지 않도록
 * 강참조로 붙잡은 할당량이 스레드 누적 할당에 잡히는지를 본다.
 */
class MemoryProbeTest {

    private static final int CHUNK_BYTES = 100_000;
    private static final int CHUNK_COUNT = 100;

    @Test
    @DisplayName("start 이후 할당한 바이트가 스레드 할당량 델타로 잡힌다")
    void shouldReportAllocatedBytes_whenThreadAllocatesAfterStart() {
        // given
        MemoryProbe probe = MemoryProbe.start();

        // when - 약 10MB 를 할당하고 강참조로 붙잡아 최적화 제거를 막는다
        List<byte[]> retained = new ArrayList<>();
        for (int i = 0; i < CHUNK_COUNT; i++) {
            retained.add(new byte[CHUNK_BYTES]);
        }
        long allocated = probe.allocatedBytes();

        // then
        assertThat(retained).hasSize(CHUNK_COUNT);
        assumeThat(allocated).as("스레드 할당량 측정을 지원하지 않는 JVM 이면 검증 대상이 아니다").isNotEqualTo(-1L);
        assertThat(allocated).isGreaterThanOrEqualTo((long) CHUNK_BYTES * CHUNK_COUNT);
    }

    @Test
    @DisplayName("델타는 직전 측정이 아니라 start 시점을 기준으로 누적된다")
    void shouldAccumulateFromStart_whenMeasuredRepeatedly() {
        // given
        MemoryProbe probe = MemoryProbe.start();
        List<byte[]> retained = new ArrayList<>();

        // when - 같은 프로브로 할당 사이사이 두 번 읽는다
        for (int i = 0; i < CHUNK_COUNT; i++) {
            retained.add(new byte[CHUNK_BYTES]);
        }
        long firstRead = probe.allocatedBytes();
        for (int i = 0; i < CHUNK_COUNT; i++) {
            retained.add(new byte[CHUNK_BYTES]);
        }
        long secondRead = probe.allocatedBytes();

        // then - 두 번째 값이 첫 번째를 포함해 커진다(읽을 때마다 초기화되지 않는다)
        assertThat(retained).hasSize(CHUNK_COUNT * 2);
        assumeThat(firstRead).as("스레드 할당량 측정을 지원하지 않는 JVM 이면 검증 대상이 아니다").isNotEqualTo(-1L);
        assertThat(secondRead).isGreaterThanOrEqualTo(firstRead + (long) CHUNK_BYTES * CHUNK_COUNT);
    }
}
