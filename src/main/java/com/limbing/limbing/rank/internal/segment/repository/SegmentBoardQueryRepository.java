package com.limbing.limbing.rank.internal.segment.repository;

import java.util.List;

import com.limbing.limbing.rank.internal.util.ClimbDateWindow;

/** [INTERNAL] 세그먼트 보드(RANK-005) 집계 조회. 모든 메서드가 한 암장 × 기간의 영상 있는 기록만 본다. */
public interface SegmentBoardQueryRepository {

    /**
     * 완등을 (사용자, 암장 난이도) 로 묶어 센다. 난이도 미입력 완등은 {@code gymDifficultyId = null} 묶음이다.
     * KOG 표본·완등 수와 Champion 칩의 원천이다.
     */
    List<UserDifficultyCompletionRow> countCompletionsByUserAndDifficulty(Long gymId, ClimbDateWindow period);

    /** 한 암장 난이도의 완등을 사용자별로 센다. */
    List<UserCompletionRow> countCompletionsByUser(Long gymId, ClimbDateWindow period, Long gymDifficultyId);

    /** 한 사용자가 완등한 암장 난이도. Champion 기본 난이도 선택용이다. */
    List<Long> findCompletedDifficultyIds(Long gymId, ClimbDateWindow period, Long userId);

    /** 완등 여부와 무관한 방문 일수와 완등 건수를 사용자별로 모은다. */
    List<UserVisitRow> summarizeVisitsByUser(Long gymId, ClimbDateWindow period);
}
