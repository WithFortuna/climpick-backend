package com.limbing.limbing.rank.internal.lookback.repository;

/** [INTERNAL] 사용자 × 암장 난이도별 표본 건수. 통합 난이도 환산 전 값이다. */
public record UserDifficultyCountRow(Long userId, Long gymDifficultyId, Long sampleCount) {
}
