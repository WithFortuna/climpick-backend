package com.limbing.limbing.user;

import java.math.BigDecimal;

/**
 * 현재 티어·레이팅 PUBLIC DTO.
 *
 * <p>{@code tier} 는 {@link Tier} 의 이름 문자열이다 — 다른 모듈의 응답이 문자열로 싣는다.
 * {@code division} 은 3=III, 2=II, 1=I 이고 단일 디비전 티어(MASTER)에서는 null 이다.
 *
 * <p>{@code floor}·{@code nextFloor}·{@code pointsToNext} 는 프로필 티어 응답과 같은 형태를 다른 모듈의 랭크 행에
 * 싣기 위한 값이다(RANK-001 ⑥). 최상위 티어(MASTER)는 위가 없어 {@code nextFloor}·{@code pointsToNext} 가 null 이다.
 *
 * @param floor        현재 디비전의 하한(포함)
 * @param nextFloor    다음 디비전의 하한
 * @param pointsToNext 다음 디비전까지 남은 레이팅
 */
public record UserTierInfo(
        String tier,
        Integer division,
        BigDecimal rating,
        BigDecimal floor,
        BigDecimal nextFloor,
        BigDecimal pointsToNext
) {
}
