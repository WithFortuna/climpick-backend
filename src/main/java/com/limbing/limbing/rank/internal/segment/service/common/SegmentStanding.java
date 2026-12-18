package com.limbing.limbing.rank.internal.segment.service.common;

import java.math.BigDecimal;

/** [INTERNAL] 순위가 붙은 세그먼트 보드 한 줄. 보는 사람과 무관한 값만 담아 캐시한다. */
public interface SegmentStanding {

    long rank();

    Long userId();

    /** 정렬 키. 커서가 이 값과 {@code userId} 로 위치를 잡는다. */
    BigDecimal score();
}
