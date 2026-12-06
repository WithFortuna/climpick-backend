package com.limbing.limbing.rank.internal.segment.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.segment.dto.PacePusherBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.PacePusherRowResponse;
import com.limbing.limbing.rank.internal.segment.service.PacePusherStandings.PacePusherStanding;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] Pace Pusher 보드 조회 (RANK-005 ⑥). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PacePusherBoardQueryService {

    private final SegmentBoardSupport segmentBoardSupport;
    private final SegmentStandingsLoader segmentStandingsLoader;

    public PacePusherBoardResponse getBoard(Long viewerId, Long gymId, String period, String cursor, int size) {
        SegmentScope scope = segmentBoardSupport.resolve(viewerId, gymId, period);
        PacePusherStandings standings =
                segmentStandingsLoader.pacePusher(scope.gymId(), scope.period(), scope.window());
        SegmentPage<PacePusherStanding> page = segmentBoardSupport.page(standings.standings(), cursor, size);
        SegmentBoardSupport.Rows<PacePusherRowResponse> rows = segmentBoardSupport.dress(viewerId,
                page.standings(), segmentBoardSupport.mine(standings.standings(), viewerId),
                PacePusherRowResponse::of);
        return new PacePusherBoardResponse(rows.mine(), rows.rows(), page.nextCursor(), page.hasNext(),
                page.total());
    }
}
