package com.limbing.limbing.user;

/**
 * 프로필 티어 (HISTORY-008). 레이팅의 절대 구간으로 정해진다.
 *
 * <p>판정은 rank 모듈이 하지만 프로필 응답이 이 enum 으로 노출하므로 user 가 공개 타입으로 소유한다.
 *
 * <p>구간 하한은 코드가 아니라 property 가 소유한다 — 컷 조정이 배포 없이 되돌릴 수 있어야 한다.
 */
public enum Tier {
    BRONZE,
    SILVER,
    GOLD,
    EMERALD,
    DIAMOND,
    RUBY,
    MASTER
}
