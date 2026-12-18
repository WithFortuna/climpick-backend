package com.limbing.limbing.rank.internal.segment.service.common;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.segment.repository.SegmentBoardQueryRepository;
import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 암장 × 기간의 (사용자, 암장 난이도) 별 완등 집계를 DB 에서 읽는다. KOG 순위와 Champion 칩이 같이 쓴다.
 * 캐시는 모른다.
 *
 * <p>보드 조회는 {@link DifficultyCompletionLoader} 의 캐시를 거친다. 성취 평가처럼 방금 공개한 기록까지 담긴 최신
 * 집계가 필요하면 이것을 바로 부른다.
 */
@Component
@RequiredArgsConstructor
public class DifficultyCompletionReader {

    private final SegmentBoardQueryRepository segmentBoardQueryRepository;

    @Transactional(readOnly = true)
    public List<UserDifficultyCompletionRow> read(Long gymId, ClimbDateWindow window) {
        return segmentBoardQueryRepository.countCompletionsByUserAndDifficulty(gymId, window);
    }
}
