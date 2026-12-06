package com.limbing.limbing.rank.internal.lookback.repository;

import java.time.LocalDate;

/** [INTERNAL] 한 사용자의 기간 창 표본 한 건. 통합 난이도 환산 전 값이다. */
public record LookbackSampleRow(Long recordId, Long gymId, Long gymDifficultyId, LocalDate climbDate,
        String thumbnailUrl) {
}
