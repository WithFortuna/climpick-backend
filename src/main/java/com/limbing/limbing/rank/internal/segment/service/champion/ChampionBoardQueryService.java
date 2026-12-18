package com.limbing.limbing.rank.internal.segment.service.champion;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.limbing.limbing.rank.internal.segment.dto.ChampionBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.ChampionDifficultyResponse;
import com.limbing.limbing.rank.internal.segment.dto.ChampionRowResponse;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionStandings.ChampionStanding;
import com.limbing.limbing.rank.internal.segment.service.common.PageInfo;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport.Rows;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentPage;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentScope;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] Champion 보드 조회 (RANK-005 ⑦). 난이도를 바꾸면 목록·내 순위가 통째로 바뀐다.
 *
 * <p>흐름 — 요청 범위 해석 → 난이도 축(칩) → 보여 줄 난이도 고르기 → 그 난이도의 순위 → 페이지 자르기 → 내 행 찾기
 * → 신원 입히기. 고를 난이도가 없으면 칩만 있는 빈 보드다.
 *
 * <p>트랜잭션을 열지 않는다 — 순위 캐시(Redis)를 트랜잭션 밖에서 다루기 위해서다. DB 읽기는 협력 객체
 * ({@link SegmentBoardSupport}, {@link ChampionStandingsRanker} 등)가 메서드마다 읽기 전용 트랜잭션으로 한다.
 */
@Service
@RequiredArgsConstructor
public class ChampionBoardQueryService {

    private final SegmentBoardSupport segmentBoardSupport;
    private final ChampionStandingsLoader championStandingsLoader;
    private final ChampionDifficultySelector championDifficultySelector;

    public ChampionBoardResponse getBoard(Long viewerId, Long gymId, String period, Long gymDifficultyId,
            String cursor, int size) {
        SegmentScope scope = segmentBoardSupport.resolve(viewerId, gymId, period);
        ChampionAxis axis = championStandingsLoader.axis(scope.gymId(), scope.period(), scope.window());
        Optional<ChampionAxis.Difficulty> selectedAxis = championDifficultySelector.select(viewerId, scope, axis, gymDifficultyId);
        if (selectedAxis.isEmpty()) {
            return emptyBoard(axis);
        }
        ChampionPage page = loadPage(viewerId, scope, selectedAxis.get(), cursor, size);
        return toResponse(axis, selectedAxis.get(), page.rows(), page.pageInfo());
    }

    /** 고른 난이도의 순위를 불러 페이지를 자르고, 페이지 행과 내 행(페이지 밖이어도)에 신원을 입힌다. */
    private ChampionPage loadPage(Long viewerId, SegmentScope scope, ChampionAxis.Difficulty selected,
            String cursor, int size) {
        List<ChampionStanding> standings = loadStandings(scope, selected);
        SegmentPage<ChampionStanding> page = segmentBoardSupport.page(standings, cursor, size);
        Optional<ChampionStanding> mine = segmentBoardSupport.mine(standings, viewerId);
        Rows<ChampionRowResponse> rows =
                segmentBoardSupport.dress(viewerId, page.standings(), mine, ChampionRowResponse::of);
        return new ChampionPage(rows, page.pageInfo());
    }

    private List<ChampionStanding> loadStandings(SegmentScope scope, ChampionAxis.Difficulty selected) {
        return championStandingsLoader.standings(scope.gymId(), scope.period(), scope.window(), selected.gymDifficultyId())
            .standings();
    }

    /** 칩이 하나도 없고 요청 난이도도 없으면 고를 난이도가 없다 — 칩(빈 목록)만 내린다. */
    private static ChampionBoardResponse emptyBoard(ChampionAxis axis) {
        return new ChampionBoardResponse(chipsOf(axis), null, null, List.of(), null, false, 0);
    }

    private static ChampionBoardResponse toResponse(ChampionAxis axis, ChampionAxis.Difficulty selected,
            Rows<ChampionRowResponse> rows, PageInfo pageInfo) {
        return new ChampionBoardResponse(chipsOf(axis), ChampionDifficultyResponse.from(selected), rows.mine(),
                rows.rows(), pageInfo.nextCursor(), pageInfo.hasNext(), pageInfo.total());
    }

    private static List<ChampionDifficultyResponse> chipsOf(ChampionAxis axis) {
        return axis.chips().stream().map(ChampionDifficultyResponse::from).toList();
    }

    /** 신원을 입힌 행과 페이지 위치. */
    private record ChampionPage(Rows<ChampionRowResponse> rows, PageInfo pageInfo) {
    }
}
