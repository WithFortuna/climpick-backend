package com.limbing.limbing.record.internal.domain;

import org.jspecify.annotations.Nullable;

/**
 * [INTERNAL] 분류와 문제 링크는 항상 함께 움직여야 하므로 한 VO 로 묶는다.
 * {@code problemId == null} 은 "분류가 부족해 특정 루트로 귀속 불가"를 뜻한다.
 *
 * <p>{@code outdated} 는 링크된 문제의 현재 탈거 여부다. {@code problemId == null} 이면 의미가 없다.
 */
public record RecordClassification(
        Long gymId,
        @Nullable Long sectorId,
        @Nullable Long gymDifficultyId,
        Long gymHoldColorId,
        @Nullable Long problemId,
        boolean outdated
) {
}
