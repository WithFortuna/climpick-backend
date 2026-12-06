package com.limbing.limbing.rank.internal.segment.repository;

import java.time.LocalDate;

/** [INTERNAL] 한 난이도 안에서 사용자별 영상 있는 완등 건수와 가장 최근 완등일. */
public record UserCompletionRow(Long userId, Long completedCount, LocalDate lastClimbDate) {
}
