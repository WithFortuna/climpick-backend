package com.limbing.limbing.gym;

/**
 * 분류(암장·섹터·난이도·홀드 색) 표기 PUBLIC DTO.
 *
 * <p>다른 모듈(예: Record)이 기록 자체가 보유한 분류 식별자를 표기로 노출할 때 사용한다.
 * 조회하지 않았거나(식별자 null) 존재하지 않는 식별자의 표기는 null 이다.
 */
public record ClassificationNames(
        String gymName,
        String sectorName,
        DifficultyNaming difficulty,
        HoldColorNaming holdColor
) {
}
