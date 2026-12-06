package com.limbing.limbing.rank.internal.celebration.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.rank.internal.celebration.dto.TierCelebrationResponse;
import com.limbing.limbing.rank.internal.celebration.dto.TierCelebrationSeenRequest;
import com.limbing.limbing.rank.internal.celebration.service.TierCelebrationQueryService;
import com.limbing.limbing.rank.internal.celebration.service.TierCelebrationSeenService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** [INTERNAL] 티어 승급 연출(RANK-009) REST API 컨트롤러. 본인 것만 다룬다. */
@RestController
@RequiredArgsConstructor
class TierCelebrationController implements TierCelebrationControllerDocs {

    private final TierCelebrationQueryService tierCelebrationQueryService;
    private final TierCelebrationSeenService tierCelebrationSeenService;

    @GetMapping("/api/v1/users/me/tier-celebration")
    public TierCelebrationResponse getTierCelebration(@AuthenticationPrincipal(expression = "userId") Long userId) {
        return tierCelebrationQueryService.getTierCelebration(userId);
    }

    @PostMapping("/api/v1/users/me/tier-celebration/seen")
    public void markSeen(@AuthenticationPrincipal(expression = "userId") Long userId,
                         @Valid @RequestBody TierCelebrationSeenRequest request) {
        tierCelebrationSeenService.markSeen(userId, request.tier());
    }
}
