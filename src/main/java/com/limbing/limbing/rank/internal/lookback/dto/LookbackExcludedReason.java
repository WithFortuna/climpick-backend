package com.limbing.limbing.rank.internal.lookback.dto;

/** [INTERNAL] 내가 톺아보기 순위에 없는 이유. */
public enum LookbackExcludedReason {
    /** 선택한 기간 창에 레이팅 표본(영상 있는 완등, 통합 난이도 매핑)이 없다. */
    UNRANKED,
    /** 켜진 조건의 내 프로필 속성이 비어 있다(RANK-004 ⑤). 입력하면 순위에 들어간다. */
    MISSING_ATTRIBUTE,
    /** 켜진 조건의 내 속성은 입력돼 있지만 선택한 구간 밖이다(예: 30대가 20대 조건 조회). 표본은 있다. */
    OUT_OF_FILTER
}
