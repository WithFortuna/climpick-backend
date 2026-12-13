package com.limbing.limbing.rank.internal.segment.service;

import org.springframework.stereotype.Service;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.rank.internal.segment.dto.KogBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.KogRowResponse;
import com.limbing.limbing.rank.internal.segment.service.KogStandings.KogStanding;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] KOG 보드 조회 (RANK-005 ⑤).
 *
 * <p>트랜잭션을 열지 않는다 — 순위 캐시(Redis)를 트랜잭션 밖에서 다루기 위해서다. DB 읽기는 협력 객체
 * ({@link SegmentBoardSupport}, {@link SegmentStandingsCalculator} 등)가 메서드마다 읽기 전용 트랜잭션으로 한다.
 */
@Service
@RequiredArgsConstructor
public class KogBoardQueryService {

    private final SegmentBoardSupport segmentBoardSupport;
    private final SegmentStandingsLoader segmentStandingsLoader;

    public KogBoardResponse getBoard(Long viewerId, Long gymId, String period, String cursor, int size) {
        SegmentScope scope = segmentBoardSupport.resolve(viewerId, gymId, period);
        KogStandings standings = segmentStandingsLoader.kog(scope.gymId(), scope.period(), scope.window());
        if (!standings.available()) {
            throw new BusinessException(RankErrorType.RANK_GYM_UNMAPPED);
        }
        SegmentPage<KogStanding> page = segmentBoardSupport.page(standings.standings(), cursor, size);
        SegmentBoardSupport.Rows<KogRowResponse> rows = segmentBoardSupport.dress(viewerId, page.standings(),
                segmentBoardSupport.mine(standings.standings(), viewerId), KogRowResponse::of);
        return new KogBoardResponse(rows.mine(), rows.rows(), page.nextCursor(), page.hasNext(), page.total());
    }
}
