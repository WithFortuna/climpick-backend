package com.limbing.limbing.record.internal.service;

import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.BiConsumer;

import org.springframework.stereotype.Component;

import com.limbing.limbing.gym.ProblemAttemptApi;
import com.limbing.limbing.record.internal.domain.Record;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 기록이 집계 대상을 드나들 때만 문제별 누적 시도 횟수를 움직인다.
 *
 * <p>전이 종류마다 따로 더하고 빼면 빼먹기 쉬우므로, 변경 전후를 비교해 실제로 달라진 만큼만 반영한다.
 * 확정(+)·삭제(−)·영상 교체(− 했다가 후처리 완료 시 다시 +)·시도 횟수 수정(차이)·문제 재귀속(이동)이
 * 모두 같은 비교 하나로 처리된다.
 */
@Component
@RequiredArgsConstructor
class ProblemAttemptCountSynchronizer {

    private final ProblemAttemptApi problemAttemptApi;

    /**
     * 변경 직전의 집계 상태. {@code problemId} 가 null 이면 집계 대상이 아니다 —
     * 아직 확정되지 않았거나, 삭제됐거나, 어떤 문제에도 귀속되지 않은 기록이다.
     */
    record RecordSnapShot(Long problemId, int attemptCount) {

        static final RecordSnapShot NONE = new RecordSnapShot(null, 0);

        static RecordSnapShot of(Record record) {
            return new RecordSnapShot(record.countsAttempts() ? record.getProblemId() : null, record.getAttemptCount());
        }
    }

    RecordSnapShot snapshot(Record record) {
        return RecordSnapShot.of(record);
    }

    /** 변화를 곧바로 DB 에 보낸다. 기록 한 건을 다루는 경로용. */
    void syncIfChanged(RecordSnapShot before, Record record) {
        accumulate(before, RecordSnapShot.of(record), problemAttemptApi::adjustAttemptCount);
    }

    /** 여러 기록을 한 트랜잭션에서 다루는 경로용. {@link DeltaBatch#apply()} 를 커밋 직전에 부른다. */
    DeltaBatch batch() {
        return new DeltaBatch();
    }

    private static void accumulate(RecordSnapShot before, RecordSnapShot after, BiConsumer<Long, Integer> sink) {
        if (Objects.equals(before.problemId(), after.problemId())) {
            if (after.problemId() != null) {
                sink.accept(after.problemId(), after.attemptCount() - before.attemptCount());
            }
            return;
        }
        // 귀속 문제가 바뀌었다면 시도 이력도 함께 옮긴다 (HISTORY-004 ⑩).
        if (before.problemId() != null) {
            sink.accept(before.problemId(), -before.attemptCount());
        }
        if (after.problemId() != null) {
            sink.accept(after.problemId(), after.attemptCount());
        }
    }

    /**
     * 트랜잭션 안에서 생긴 변화를 모아 두었다가 문제별 순 델타를 한 번씩 보낸다.
     *
     * <p>델타 UPDATE 는 문제 행의 X 락을 커밋까지 쥔다. 문제 행은 사용자 간 공유라 보내는 시점을 커밋 직전으로
     * 미룰수록 다른 사용자의 같은 문제 기록이 덜 기다리고, 문제 ID 오름차순으로 보내면 두 트랜잭션의 락 획득
     * 순서가 같아져 데드락이 나지 않는다. 같은 문제를 여러 번 건드린 변화는 합쳐져 UPDATE 하나가 된다.
     */
    class DeltaBatch {

        private final SortedMap<Long, Integer> deltas = new TreeMap<>();

        void record(RecordSnapShot before, Record record) {
            accumulate(before, RecordSnapShot.of(record), (problemId, delta) -> deltas.merge(problemId, delta, Integer::sum));
        }

        void apply() {
            deltas.forEach((problemId, delta) -> {
                if (delta != 0) {
                    problemAttemptApi.adjustAttemptCount(problemId, delta);
                }
            });
            deltas.clear();
        }
    }
}
