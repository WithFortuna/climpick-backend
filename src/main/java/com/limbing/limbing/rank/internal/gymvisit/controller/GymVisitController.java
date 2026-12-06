package com.limbing.limbing.rank.internal.gymvisit.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.rank.internal.gymvisit.dto.GymVisitRequest;
import com.limbing.limbing.rank.internal.gymvisit.dto.GymVisitResponse;
import com.limbing.limbing.rank.internal.gymvisit.service.GymVisitQueryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** [INTERNAL] 지도(암장별 방문 빈도) REST API 컨트롤러 (RANK-007). */
@RestController
@RequiredArgsConstructor
class GymVisitController implements GymVisitControllerDocs {

    private final GymVisitQueryService gymVisitQueryService;

    @GetMapping("/api/v1/users/me/gym-visits")
    public GymVisitResponse getGymVisits(
        @AuthenticationPrincipal(expression = "userId") Long userId,
        @ParameterObject @Valid @ModelAttribute GymVisitRequest request
    ) {
        return gymVisitQueryService.getGymVisits(userId, request);
    }
}
