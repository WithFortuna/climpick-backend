package com.limbing.limbing.gym;

/**
 * 암장 난이도 한 항목의 PUBLIC DTO. 표기에 더해 통합 난이도 매핑까지 실어, 소비자(AI 스코어링 등)가
 * 그 암장의 난이도 체계 전체와 각 단계의 상대 위치를 한 번에 알 수 있게 한다.
 *
 * @param standardDifficultyId 매핑된 통합 난이도. 미매핑이면 null
 */
public record GymDifficultyInfo(
        Long gymDifficultyId,
        DifficultyNaming naming,
        int sortOrder,
        Long standardDifficultyId
) {
}
