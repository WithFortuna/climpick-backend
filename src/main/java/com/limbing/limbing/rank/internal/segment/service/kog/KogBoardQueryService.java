package com.limbing.limbing.rank.internal.segment.service.kog;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.rank.internal.segment.dto.KogBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.KogRowResponse;
import com.limbing.limbing.rank.internal.segment.service.common.PageInfo;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport.Rows;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentPage;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentScope;
import com.limbing.limbing.rank.internal.segment.service.kog.KogStandings.KogStanding;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] KOG 보드 조회 (RANK-005 ⑤).
 *
 * <p>트랜잭션을 열지 않는다 — 순위 캐시(Redis)를 트랜잭션 밖에서 다루기 위해서다. DB 읽기는 협력 객체
 * ({@link SegmentBoardSupport}, {@link KogStandingsRanker} 등)가 메서드마다 읽기 전용 트랜잭션으로 한다.
 */
@Service
@RequiredArgsConstructor
public class KogBoardQueryService {

    private final SegmentBoardSupport segmentBoardSupport;
    private final KogStandingsLoader kogStandingsLoader;

    public KogBoardResponse getBoard(Long viewerId, Long gymId, String period, String cursor, int size) {
        SegmentScope scope = segmentBoardSupport.resolve(viewerId, gymId, period);
        KogPage page = loadPage(viewerId, scope, cursor, size);
        return toResponse(page.rows(), page.pageInfo());
    }

    /** KOG 순위를 불러 페이지를 자르고, 페이지 행과 내 행(페이지 밖이어도)에 신원을 입힌다. */
    private KogPage loadPage(Long viewerId, SegmentScope scope, String cursor, int size) {
        List<KogStanding> standings = loadStandings(scope);
        SegmentPage<KogStanding> page = segmentBoardSupport.page(standings, cursor, size);
        Optional<KogStanding> mine = segmentBoardSupport.mine(standings, viewerId);
        Rows<KogRowResponse> rows = segmentBoardSupport.dress(viewerId, page.standings(), mine, KogRowResponse::of);
        return new KogPage(rows, page.pageInfo());
    }

    /** 통합 난이도 미매핑 암장은 KOG 순위가 없다 — {@code RANK_GYM_UNMAPPED} 로 거부한다. */
    private List<KogStanding> loadStandings(SegmentScope scope) {
        KogStandings standings = kogStandingsLoader.standings(scope.gymId(), scope.period(), scope.window());
        if (!standings.available()) {
            throw new BusinessException(RankErrorType.RANK_GYM_UNMAPPED);
        }
        return standings.standings();
    }

    private static KogBoardResponse toResponse(Rows<KogRowResponse> rows, PageInfo pageInfo) {
        return new KogBoardResponse(rows.mine(), rows.rows(), pageInfo.nextCursor(), pageInfo.hasNext(),
                pageInfo.total());
    }

    /** 신원을 입힌 행과 페이지 위치. */
    private record KogPage(Rows<KogRowResponse> rows, PageInfo pageInfo) {
    }
}
