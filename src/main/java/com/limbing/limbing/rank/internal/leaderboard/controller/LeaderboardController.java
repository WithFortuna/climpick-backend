package com.limbing.limbing.rank.internal.leaderboard.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardResponse;
import com.limbing.limbing.rank.internal.leaderboard.service.GetLeaderboardUseCase;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 리더보드(RANK-003) 목록 REST API 컨트롤러. 내 점수 상세는 {@code LeaderboardDetailController} 가 응답한다. */
@RestController
@RequiredArgsConstructor
class LeaderboardController implements LeaderboardControllerDocs {

    private final GetLeaderboardUseCase getLeaderboardUseCase;

    @GetMapping("/api/v1/ranks/leaderboard")
    public LeaderboardResponse getLeaderboard(
            @AuthenticationPrincipal(expression = "userId") Long viewerId,
            @RequestParam(defaultValue = "ALL") String scope,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size
    ) {
        return getLeaderboardUseCase.getLeaderboard(viewerId, scope, cursor, size);
    }
}
