package com.limbing.limbing.rank.internal.rating.service;

/**
 * [INTERNAL] 레이팅 재계산 뒤 성취 스냅샷을 어떻게 맞출지 (RANK-008).
 */
public enum RatingRefreshMode {

    /** 사용자 행동(기록 등록·수정·삭제)이 띄운 재계산. 반영되면 성취를 평가해 알린다. */
    NOTIFY,

    /** 배치·관리자 정정·매핑 변경이 띄운 재계산. 알리지 않고 스냅샷만 현재값으로 덮어쓴다. */
    SILENT
}
