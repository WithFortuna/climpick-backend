package com.limbing.limbing.rank.internal.segment.service.pacepusher;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.limbing.limbing.rank.internal.segment.dto.PacePusherBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.PacePusherRowResponse;
import com.limbing.limbing.rank.internal.segment.service.common.PageInfo;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport.Rows;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentPage;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentScope;
import com.limbing.limbing.rank.internal.segment.service.pacepusher.PacePusherStandings.PacePusherStanding;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] Pace Pusher 보드 조회 (RANK-005 ⑥).
 *
 * <p>트랜잭션을 열지 않는다 — 순위 캐시(Redis)를 트랜잭션 밖에서 다루기 위해서다. DB 읽기는 협력 객체
 * ({@link SegmentBoardSupport}, {@link PacePusherStandingsRanker} 등)가 메서드마다 읽기 전용 트랜잭션으로 한다.
 */
@Service
@RequiredArgsConstructor
public class PacePusherBoardQueryService {

    private final SegmentBoardSupport segmentBoardSupport;
    private final PacePusherStandingsLoader pacePusherStandingsLoader;

    public PacePusherBoardResponse getBoard(Long viewerId, Long gymId, String period, String cursor, int size) {
        SegmentScope scope = segmentBoardSupport.resolve(viewerId, gymId, period);
        PacePusherPage page = loadPage(viewerId, scope, cursor, size);
        return toResponse(page.rows(), page.pageInfo());
    }

    /** Pace Pusher 순위를 불러 페이지를 자르고, 페이지 행과 내 행(페이지 밖이어도)에 신원을 입힌다. */
    private PacePusherPage loadPage(Long viewerId, SegmentScope scope, String cursor, int size) {
        List<PacePusherStanding> standings = loadStandings(scope);
        SegmentPage<PacePusherStanding> page = segmentBoardSupport.page(standings, cursor, size);
        Optional<PacePusherStanding> mine = segmentBoardSupport.mine(standings, viewerId);
        Rows<PacePusherRowResponse> rows =
                segmentBoardSupport.dress(viewerId, page.standings(), mine, PacePusherRowResponse::of);
        return new PacePusherPage(rows, page.pageInfo());
    }

    private List<PacePusherStanding> loadStandings(SegmentScope scope) {
        return pacePusherStandingsLoader.standings(scope.gymId(), scope.period(), scope.window()).standings();
    }

    private static PacePusherBoardResponse toResponse(Rows<PacePusherRowResponse> rows, PageInfo pageInfo) {
        return new PacePusherBoardResponse(rows.mine(), rows.rows(), pageInfo.nextCursor(), pageInfo.hasNext(),
                pageInfo.total());
    }

    /** 신원을 입힌 행과 페이지 위치. */
    private record PacePusherPage(Rows<PacePusherRowResponse> rows, PageInfo pageInfo) {
    }
}
