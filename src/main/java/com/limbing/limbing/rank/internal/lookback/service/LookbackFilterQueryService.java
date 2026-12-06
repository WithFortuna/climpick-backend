package com.limbing.limbing.rank.internal.lookback.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.config.LookbackBandProperties;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackFiltersResponse;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 톺아보기 조건 구간 목록 조회 (RANK-004 ④). 설정값만 읽는다. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class LookbackFilterQueryService {

    private final LookbackBandProperties lookbackBandProperties;

    public LookbackFiltersResponse getFilters() {
        return LookbackFiltersResponse.from(lookbackBandProperties);
    }
}
