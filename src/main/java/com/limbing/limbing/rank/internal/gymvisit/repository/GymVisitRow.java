package com.limbing.limbing.rank.internal.gymvisit.repository;

/** [INTERNAL] 한 암장의 기간 내 방문 집계 (RANK-007). */
public record GymVisitRow(
        Long gymId,
        Long visitCount,
        Long completedCount
) {
}
