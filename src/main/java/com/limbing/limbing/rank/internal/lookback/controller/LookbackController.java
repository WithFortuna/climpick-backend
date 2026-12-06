package com.limbing.limbing.rank.internal.lookback.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailRequest;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackFiltersResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackRequest;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackResponse;
import com.limbing.limbing.rank.internal.lookback.service.LookbackDetailQueryService;
import com.limbing.limbing.rank.internal.lookback.service.LookbackFilterQueryService;
import com.limbing.limbing.rank.internal.lookback.service.LookbackRankingQueryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** [INTERNAL] 랭킹 › 톺아보기 REST API 컨트롤러 (RANK-004). */
@RestController
@RequiredArgsConstructor
class LookbackController implements LookbackControllerDocs {

    private final LookbackFilterQueryService lookbackFilterQueryService;
    private final LookbackRankingQueryService lookbackRankingQueryService;
    private final LookbackDetailQueryService lookbackDetailQueryService;

    @GetMapping("/api/v1/ranks/lookback/filters")
    public LookbackFiltersResponse getFilters() {
        return lookbackFilterQueryService.getFilters();
    }

    @GetMapping("/api/v1/ranks/lookback")
    public LookbackResponse getRanking(
        @AuthenticationPrincipal(expression = "userId") Long viewerId,
        @ParameterObject @Valid @ModelAttribute LookbackRequest request
    ) {
        return lookbackRankingQueryService.getRanking(viewerId, request);
    }

    @GetMapping("/api/v1/ranks/lookback/me")
    public LookbackDetailResponse getMyDetail(
        @AuthenticationPrincipal(expression = "userId") Long viewerId,
        @ParameterObject @Valid @ModelAttribute LookbackDetailRequest request
    ) {
        return lookbackDetailQueryService.getMyDetail(viewerId, request);
    }
}
