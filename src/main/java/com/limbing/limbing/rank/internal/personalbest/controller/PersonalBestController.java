package com.limbing.limbing.rank.internal.personalbest.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestRequest;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestResponse;
import com.limbing.limbing.rank.internal.personalbest.service.PersonalBestQueryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** [INTERNAL] Personal Best REST API 컨트롤러 (RANK-006). */
@RestController
@RequiredArgsConstructor
class PersonalBestController implements PersonalBestControllerDocs {

    private final PersonalBestQueryService personalBestQueryService;

    @GetMapping("/api/v1/users/me/personal-best")
    public PersonalBestResponse getPersonalBest(
        @AuthenticationPrincipal(expression = "userId") Long userId,
        @ParameterObject @Valid @ModelAttribute PersonalBestRequest request
    ) {
        return personalBestQueryService.getPersonalBest(userId, request);
    }
}
