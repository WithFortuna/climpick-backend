package com.limbing.limbing.rank.internal.gymvisit.repository;

import java.util.List;

import com.limbing.limbing.rank.internal.util.ClimbDateWindow;

/** [INTERNAL] 지도(암장별 방문 빈도) 조회 (RANK-007). {@code records} 만 읽는다. */
public interface GymVisitQueryRepository {

    /** 방문 횟수 = 그 암장의 고유 등반일 수, 완등 수 = 완등 기록 건수(HISTORY-004 ⑯·⑲). */
    List<GymVisitRow> summarizeVisitsByGym(Long userId, ClimbDateWindow window);
}
