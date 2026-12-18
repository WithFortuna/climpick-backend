package com.limbing.limbing.rank.internal.segment.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.limbing.limbing.rank.internal.segment.dto.ChampionDifficultyResponse;
import com.limbing.limbing.rank.internal.segment.dto.ChampionRowResponse;
import com.limbing.limbing.rank.internal.segment.dto.KogRowResponse;
import com.limbing.limbing.rank.internal.segment.dto.PacePusherRowResponse;
import com.limbing.limbing.rank.internal.segment.dto.SegmentIdentity;
import com.limbing.limbing.rank.internal.segment.dto.SegmentSummaryResponse;
import com.limbing.limbing.rank.internal.segment.dto.SegmentSummaryResponse.ChampionPreview;
import com.limbing.limbing.rank.internal.segment.dto.SegmentSummaryResponse.KogPreview;
import com.limbing.limbing.rank.internal.segment.dto.SegmentSummaryResponse.PacePusherPreview;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionAxis;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionDifficultySelector;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionStandings.ChampionStanding;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionStandingsLoader;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentScope;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentStanding;
import com.limbing.limbing.rank.internal.segment.service.kog.KogStandings;
import com.limbing.limbing.rank.internal.segment.service.kog.KogStandings.KogStanding;
import com.limbing.limbing.rank.internal.segment.service.kog.KogStandingsLoader;
import com.limbing.limbing.rank.internal.segment.service.pacepusher.PacePusherStandings.PacePusherStanding;
import com.limbing.limbing.rank.internal.segment.service.pacepusher.PacePusherStandingsLoader;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 세그먼트 보드 메인 (RANK-005 ④) — 세 보드의 캐시된 순위에서 1·2·3위와 내 행만 뽑는다.
 *
 * <p>신원(차단 목록·사용자 요약)은 세 보드에 보일 사용자를 모아 한 번만 부른다.
 *
 * <p>트랜잭션을 열지 않는다 — 순위 캐시(Redis)를 트랜잭션 밖에서 다루기 위해서다. DB 읽기는 협력 객체
 * ({@link SegmentBoardSupport}, 보드별 ranker 등)가 메서드마다 읽기 전용 트랜잭션으로 한다.
 */
@Service
@RequiredArgsConstructor
public class SegmentSummaryQueryService {

    private final SegmentBoardSupport segmentBoardSupport;
    private final KogStandingsLoader kogStandingsLoader;
    private final PacePusherStandingsLoader pacePusherStandingsLoader;
    private final ChampionStandingsLoader championStandingsLoader;
    private final ChampionDifficultySelector championDifficultySelector;

    public SegmentSummaryResponse getSummary(Long viewerId, Long gymId, String period) {
        SegmentScope scope = segmentBoardSupport.resolve(viewerId, gymId, period);

        KogStandings kog = kogStandingsLoader.standings(scope.gymId(), scope.period(), scope.window());
        Preview<KogStanding> kogPreview = preview(kog.standings(), viewerId);
        Preview<PacePusherStanding> pacePreview = preview(
                pacePusherStandingsLoader.standings(scope.gymId(), scope.period(), scope.window()).standings(),
                viewerId);
        ChampionAxis axis = championStandingsLoader.axis(scope.gymId(), scope.period(), scope.window());
        Optional<ChampionAxis.Difficulty> difficulty =
                championDifficultySelector.select(viewerId, scope, axis, null);
        Preview<ChampionStanding> championPreview = preview(difficulty
                .map(selected -> championStandingsLoader.standings(scope.gymId(), scope.period(), scope.window(),
                        selected.gymDifficultyId()).standings())
                .orElse(List.of()), viewerId);

        Set<Long> displayedUserIds = new HashSet<>();
        Stream.of(kogPreview, pacePreview, championPreview)
                .forEach(preview -> displayedUserIds.addAll(preview.userIds()));
        Map<Long, SegmentIdentity> identities = segmentBoardSupport.identities(viewerId, displayedUserIds);

        SegmentBoardSupport.Rows<KogRowResponse> kogRows = segmentBoardSupport.dress(
                kogPreview.top(), kogPreview.mine(), identities, KogRowResponse::of);
        SegmentBoardSupport.Rows<PacePusherRowResponse> paceRows = segmentBoardSupport.dress(
                pacePreview.top(), pacePreview.mine(), identities, PacePusherRowResponse::of);
        SegmentBoardSupport.Rows<ChampionRowResponse> championRows = segmentBoardSupport.dress(
                championPreview.top(), championPreview.mine(), identities, ChampionRowResponse::of);

        return new SegmentSummaryResponse(
                scope.gym(),
                scope.period(),
                new KogPreview(kog.available(), kogRows.rows(), kogRows.mine()),
                new PacePusherPreview(paceRows.rows(), paceRows.mine()),
                new ChampionPreview(difficulty.map(ChampionDifficultyResponse::from).orElse(null),
                        championRows.rows(), championRows.mine()));
    }

    private <S extends SegmentStanding> Preview<S> preview(List<S> standings, Long viewerId) {
        return new Preview<>(segmentBoardSupport.top(standings), segmentBoardSupport.mine(standings, viewerId));
    }

    /** 신원을 입히기 전의 1·2·3위와 내 순위. */
    private record Preview<S extends SegmentStanding>(List<S> top, Optional<S> mine) {

        List<Long> userIds() {
            return Stream.concat(top.stream(), mine.stream()).map(SegmentStanding::userId).toList();
        }
    }
}
