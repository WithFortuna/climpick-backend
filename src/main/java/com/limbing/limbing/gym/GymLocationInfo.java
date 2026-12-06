package com.limbing.limbing.gym;

import java.math.BigDecimal;

/** 암장 위치 PUBLIC DTO. 활성 암장만 담기며 좌표가 아직 없는 암장은 위도·경도가 null 이다. */
public record GymLocationInfo(
        Long gymId,
        String name,
        String region,
        BigDecimal latitude,
        BigDecimal longitude
) {
}
