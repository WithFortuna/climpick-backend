package com.limbing.limbing.rank.internal.leaderboard.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardDetailResponse;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardDetailQueryService;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 리더보드 내 점수 상세(RANK-003 ⑤) REST API 컨트롤러. 목록은 {@code LeaderboardController} 가 응답한다. */
@RestController
@RequiredArgsConstructor
class LeaderboardDetailController implements LeaderboardDetailControllerDocs {

    private final LeaderboardDetailQueryService leaderboardDetailQueryService;

    @GetMapping("/api/v1/ranks/leaderboard/me")
    public LeaderboardDetailResponse getMyDetail(
            @AuthenticationPrincipal(expression = "userId") Long userId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size
    ) {
        return leaderboardDetailQueryService.getDetail(userId, cursor, size);
    }
}
