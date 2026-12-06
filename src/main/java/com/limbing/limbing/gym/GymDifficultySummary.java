package com.limbing.limbing.gym;

/**
 * 암장 난이도의 요약 PUBLIC DTO. 표기에 더해 정렬 순서와 상태를 함께 내린다.
 *
 * <p>{@code status} 는 {@code boolean active} 로 접지 않는다. 판정을 gym 이 미리 접어 버리면
 * 소비자가 다른 기준(예: 검수 대기만 따로 표시)을 쓸 수 없기 때문이다. 상태 enum 은 gym 내부
 * 소유라 {@link DifficultyNaming#type()} 과 같이 문자열로 노출한다.
 */
public record GymDifficultySummary(
        Long gymDifficultyId,
        DifficultyNaming naming,
        int sortOrder,
        String status
) {
}
