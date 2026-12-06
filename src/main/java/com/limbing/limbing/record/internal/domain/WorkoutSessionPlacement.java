package com.limbing.limbing.record.internal.domain;

import org.jspecify.annotations.Nullable;

/**
 * [INTERNAL] 기록이 어느 운동 세션의 몇 번째 항목인지.
 *
 * <p>{@code clientRecordId} 는 배치 응답의 매칭 키다. 멱등 재요청에서 최초 생성분을 그대로 돌려주려면
 * 순서까지 복원해야 하므로 {@code displayOrder} 와 함께 저장한다.
 *
 * <p>세션 없이 등록된 기록은 {@link #none()} 이다 — 타이머를 쓰지 않아도 기록 등록은 가능하다.
 */
public record WorkoutSessionPlacement(
        @Nullable Long workoutSessionId,
        @Nullable String clientRecordId,
        @Nullable Integer displayOrder
) {

    private static final WorkoutSessionPlacement NONE = new WorkoutSessionPlacement(null, null, null);

    public static WorkoutSessionPlacement none() {
        return NONE;
    }

    public static WorkoutSessionPlacement of(Long workoutSessionId, String clientRecordId, Integer displayOrder) {
        return new WorkoutSessionPlacement(workoutSessionId, clientRecordId, displayOrder);
    }
}
