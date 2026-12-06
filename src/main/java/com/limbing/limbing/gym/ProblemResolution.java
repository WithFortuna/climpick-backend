package com.limbing.limbing.gym;

import org.jspecify.annotations.Nullable;

/**
 * 분류 해석 결과.
 *
 * <p>{@code outdated} 는 해석된 문제의 현재 탈거 여부다. 과거 시기 등반일은 이미 탈거된 세대의 문제에 링크되는데,
 * 그 문제의 탈거 이벤트는 이미 지나가 다시 발화하지 않는다. 링크 시점에 상태를 함께 내려보내야
 * 뒤늦게 등록된 기록도 올바른 탈거 표시를 갖는다.
 */
public record ProblemResolution(
        Long gymId,
        @Nullable Long problemId,
        boolean outdated
) {

    public boolean isLinked() {
        return problemId != null;
    }
}
