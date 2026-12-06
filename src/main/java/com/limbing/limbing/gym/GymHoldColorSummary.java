package com.limbing.limbing.gym;

/**
 * 암장 홀드 색의 요약 PUBLIC DTO. 표기에 더해 정렬 순서와 상태를 함께 내린다.
 *
 * <p>상태는 {@link GymDifficultySummary} 와 같은 이유로 문자열이다 — 상태 enum 은 gym 내부 소유다.
 */
public record GymHoldColorSummary(
        Long gymHoldColorId,
        HoldColorNaming naming,
        int sortOrder,
        String status
) {
}
