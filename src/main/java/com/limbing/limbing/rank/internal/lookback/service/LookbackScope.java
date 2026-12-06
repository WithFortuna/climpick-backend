package com.limbing.limbing.rank.internal.lookback.service;

/** [INTERNAL] 톺아보기 범위 (RANK-004 ③). */
enum LookbackScope {
    /** 모든 ACTIVE 사용자. */
    ALL,
    /** 조회 시점의 크루 ACTIVE 멤버. 소속 이력이 아니라 현재 소속만 본다. */
    CREW,
    /** 내가 팔로우하는 사용자 + 나. */
    FOLLOWING
}
