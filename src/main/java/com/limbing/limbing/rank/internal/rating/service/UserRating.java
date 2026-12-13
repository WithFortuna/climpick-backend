package com.limbing.limbing.rank.internal.rating.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * [INTERNAL] 레이팅 계산 결과.
 *
 * <p>{@code sampleCount} 와 {@code completedRecordCount} 를 <b>따로 들고 있어야 한다.</b> 상위 200 절단은
 * 1 항(본점수)에만 걸리고 2 항의 지수 n 은 창 전체를 보기 때문이다. 하나로 합치면 완등 250 건인
 * 사용자의 볼륨 보너스가 {@code 0.99²⁰⁰} 로 계산되어 "n 에 상한이 없다"는 규정이 깨진다.
 *
 * @param sampleCount          {@code min(completedRecordCount, 200)}. 저장·응답에 나가는 값
 * @param completedRecordCount 창 안의 영상 있는 완등 기록 수(같은 문제 재완등도 각각). 상한 없음
 * @param unmappedGymIds       창 안의 기록이 속한 암장 중 통합 난이도가 매핑되지 않은 난이도를 가진 암장.
 *                             비어 있지 않으면 레이팅에서 빠진 기록이 있다는 뜻이라 프로필이 제보를 유도한다
 */
record UserRating(BigDecimal score, int sampleCount, int completedRecordCount, List<Long> unmappedGymIds) {

    static UserRating unavailable(List<Long> unmappedGymIds) {
        return new UserRating(null, 0, 0, unmappedGymIds);
    }
}
