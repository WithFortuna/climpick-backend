package com.limbing.limbing.rank.internal.segment.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.segment.dto.ChampionBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.ChampionDifficultyResponse;
import com.limbing.limbing.rank.internal.segment.dto.ChampionRowResponse;
import com.limbing.limbing.rank.internal.segment.service.ChampionStandings.ChampionStanding;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] Champion 보드 조회 (RANK-005 ⑦). 난이도를 바꾸면 목록·내 순위가 통째로 바뀐다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChampionBoardQueryService {

    private final SegmentBoardSupport segmentBoardSupport;
    private final SegmentStandingsLoader segmentStandingsLoader;
    private final ChampionDifficultySelector championDifficultySelector;

    public ChampionBoardResponse getBoard(Long viewerId, Long gymId, String period, Long gymDifficultyId,
            String cursor, int size) {
        SegmentScope scope = segmentBoardSupport.resolve(viewerId, gymId, period);
        ChampionAxis axis = segmentStandingsLoader.championAxis(scope.gymId(), scope.period(), scope.window());
        List<ChampionDifficultyResponse> chips = axis.chips().stream().map(ChampionDifficultyResponse::from).toList();
        Optional<ChampionAxis.Difficulty> selected =
                championDifficultySelector.select(viewerId, scope, axis, gymDifficultyId);
        if (selected.isEmpty()) {
            return new ChampionBoardResponse(chips, null, null, List.of(), null, false, 0);
        }
        List<ChampionStanding> standings = segmentStandingsLoader.champion(scope.gymId(), scope.period(),
                scope.window(), selected.get().gymDifficultyId()).standings();
        SegmentPage<ChampionStanding> page = segmentBoardSupport.page(standings, cursor, size);
        SegmentBoardSupport.Rows<ChampionRowResponse> rows = segmentBoardSupport.dress(viewerId, page.standings(),
                segmentBoardSupport.mine(standings, viewerId), ChampionRowResponse::of);
        return new ChampionBoardResponse(chips, ChampionDifficultyResponse.from(selected.get()), rows.mine(),
                rows.rows(), page.nextCursor(), page.hasNext(), page.total());
    }
}
