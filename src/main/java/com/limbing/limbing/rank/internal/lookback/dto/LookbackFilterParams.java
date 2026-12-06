package com.limbing.limbing.rank.internal.lookback.dto;

/** [INTERNAL] 톺아보기 목록과 내 점수 상세가 공유하는 필터 파라미터. 두 화면은 같은 모집단을 본다. */
public interface LookbackFilterParams {

    String period();

    Integer year();

    Integer month();

    String scope();

    Long crewId();

    String gender();

    String ageBand();

    String weightBand();

    String heightBand();

    String reachBand();
}
