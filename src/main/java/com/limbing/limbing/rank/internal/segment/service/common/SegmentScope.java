package com.limbing.limbing.rank.internal.segment.service.common;

import com.limbing.limbing.rank.internal.segment.dto.SegmentGymResponse;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

/** [INTERNAL] 검증을 마친 요청 범위 — 활성 암장 1개 × 보는 사람 timezone 기준 진행 중인 연·월. */
public record SegmentScope(SegmentGymResponse gym, SegmentPeriod period, ClimbDateWindow window) {

    public Long gymId() {
        return gym.gymId();
    }
}
