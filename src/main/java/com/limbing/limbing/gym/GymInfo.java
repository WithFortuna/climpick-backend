package com.limbing.limbing.gym;

/**
 * 암장 표시용 PUBLIC DTO.
 *
 * <p>다른 모듈(예: Crew, Record)이 암장 이름·지역·대표 이미지를 함께 보여줄 때 사용한다. 활성 암장만 담긴다.
 */
public record GymInfo(
        Long gymId,
        String name,
        String region,
        String imageUrl
) {
}
