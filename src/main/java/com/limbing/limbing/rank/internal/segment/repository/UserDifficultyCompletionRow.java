package com.limbing.limbing.rank.internal.segment.repository;

/** [INTERNAL] 한 사용자가 한 암장 난이도에서 남긴 영상 있는 완등 건수. 난이도 미입력이면 {@code gymDifficultyId} 는 null. */
public record UserDifficultyCompletionRow(Long userId, Long gymDifficultyId, Long completedCount) {
}
