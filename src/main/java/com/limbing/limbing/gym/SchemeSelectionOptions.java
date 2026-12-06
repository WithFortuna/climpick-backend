package com.limbing.limbing.gym;

import java.util.List;

/**
 * 기록 생성·수정에서 새로 고를 수 있는 분류 선택지 PUBLIC DTO.
 *
 * @param selectable   암장이 활성이라 분류를 새로 고를 수 있는지. 비활성·없는 암장이면 false 이고 두 목록이 비어 있다
 * @param difficulties 고를 수 있는 난이도(정렬 순서 오름차순)
 * @param holdColors   고를 수 있는 홀드 색(정렬 순서 오름차순)
 */
public record SchemeSelectionOptions(
        boolean selectable,
        List<GymDifficultySummary> difficulties,
        List<GymHoldColorSummary> holdColors
) {

    public static SchemeSelectionOptions unavailable() {
        return new SchemeSelectionOptions(false, List.of(), List.of());
    }
}
