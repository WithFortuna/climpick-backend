package com.limbing.limbing.gym;

/**
 * 암장 홀드 색 한 항목의 PUBLIC DTO. 색 인식 입력(AI 스코어링 등)처럼 이름 없이 색 값만 필요한 소비자용이다.
 */
public record GymHoldColorInfo(
        Long gymHoldColorId,
        String hexCode
) {
}
