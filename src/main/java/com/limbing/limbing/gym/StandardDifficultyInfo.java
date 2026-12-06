package com.limbing.limbing.gym;

/**
 * 통합 난이도(standard difficulty) PUBLIC DTO.
 *
 * <p>짐 난이도가 매핑된 표준 난이도 체계(예: "V5")를 나타낸다.
 */
public record StandardDifficultyInfo(
        Long standardDifficultyId,
        String name,
        int scoreValue
) {
}
