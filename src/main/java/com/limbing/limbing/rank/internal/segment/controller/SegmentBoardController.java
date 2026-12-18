package com.limbing.limbing.rank.internal.segment.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.rank.internal.segment.dto.ChampionBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.KogBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.PacePusherBoardResponse;
import com.limbing.limbing.rank.internal.segment.dto.SegmentSummaryResponse;
import com.limbing.limbing.rank.internal.segment.service.SegmentSummaryQueryService;
import com.limbing.limbing.rank.internal.segment.service.champion.ChampionBoardQueryService;
import com.limbing.limbing.rank.internal.segment.service.kog.KogBoardQueryService;
import com.limbing.limbing.rank.internal.segment.service.pacepusher.PacePusherBoardQueryService;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 세그먼트 보드 REST API 컨트롤러 (RANK-005). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/ranks/segments/{gymId}")
class SegmentBoardController implements SegmentBoardControllerDocs {

    private static final String DEFAULT_PERIOD = "MONTH";
    private static final String DEFAULT_SIZE = "20";

    private final SegmentSummaryQueryService segmentSummaryQueryService;
    private final KogBoardQueryService kogBoardQueryService;
    private final PacePusherBoardQueryService pacePusherBoardQueryService;
    private final ChampionBoardQueryService championBoardQueryService;

    @GetMapping
    public SegmentSummaryResponse getSummary(
            @AuthenticationPrincipal(expression = "userId") Long viewerId,
            @PathVariable Long gymId,
            @RequestParam(defaultValue = DEFAULT_PERIOD) String period
    ) {
        return segmentSummaryQueryService.getSummary(viewerId, gymId, period);
    }

    @GetMapping("/kog")
    public KogBoardResponse getKog(
            @AuthenticationPrincipal(expression = "userId") Long viewerId,
            @PathVariable Long gymId,
            @RequestParam(defaultValue = DEFAULT_PERIOD) String period,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = DEFAULT_SIZE) int size
    ) {
        return kogBoardQueryService.getBoard(viewerId, gymId, period, cursor, size);
    }

    @GetMapping("/pace-pusher")
    public PacePusherBoardResponse getPacePusher(
            @AuthenticationPrincipal(expression = "userId") Long viewerId,
            @PathVariable Long gymId,
            @RequestParam(defaultValue = DEFAULT_PERIOD) String period,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = DEFAULT_SIZE) int size
    ) {
        return pacePusherBoardQueryService.getBoard(viewerId, gymId, period, cursor, size);
    }

    @GetMapping("/champion")
    public ChampionBoardResponse getChampion(
            @AuthenticationPrincipal(expression = "userId") Long viewerId,
            @PathVariable Long gymId,
            @RequestParam(defaultValue = DEFAULT_PERIOD) String period,
            @RequestParam(required = false) Long gymDifficultyId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = DEFAULT_SIZE) int size
    ) {
        return championBoardQueryService.getBoard(viewerId, gymId, period, gymDifficultyId, cursor, size);
    }
}
