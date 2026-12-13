package com.limbing.limbing.rank.internal.rating.controller;

import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.config.RatingAsyncConfig;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.rank.internal.rating.service.RatingFullRecalculationService;

@RestController
@RequestMapping("/api/v1/admin/ratings")
@PreAuthorize("hasRole('ADMIN')")
class RatingAdminController implements RatingAdminControllerDocs {

    private final RatingFullRecalculationService ratingFullRecalculationService;
    private final Executor fullRecalculationExecutor;

    RatingAdminController(RatingFullRecalculationService ratingFullRecalculationService,
            @Qualifier(RatingAsyncConfig.RATING_FULL_RECALCULATION_EXECUTOR) Executor fullRecalculationExecutor) {
        this.ratingFullRecalculationService = ratingFullRecalculationService;
        this.fullRecalculationExecutor = fullRecalculationExecutor;
    }

    @Override
    @PostMapping("/recalculation")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void recalculateAll() {
        try {
            fullRecalculationExecutor.execute(ratingFullRecalculationService::recalculateAll);
        } catch (TaskRejectedException e) {
            throw new BusinessException(RankErrorType.RANK_RECALCULATION_IN_PROGRESS);
        }
    }

    @Override
    @DeleteMapping("/legacy-event-publications")
    public LegacyPublicationDiscardResponse discardLegacyPublications() {
        return new LegacyPublicationDiscardResponse(ratingFullRecalculationService.discardLegacyPublications());
    }
}
