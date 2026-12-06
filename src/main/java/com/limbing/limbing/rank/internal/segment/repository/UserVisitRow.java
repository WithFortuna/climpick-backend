package com.limbing.limbing.rank.internal.segment.repository;

/** [INTERNAL] 사용자별 방문 일수(영상 있는 기록의 고유 등반일 수)와 영상 있는 완등 건수. */
public record UserVisitRow(Long userId, Long visitDays, Long completedCount) {
}
