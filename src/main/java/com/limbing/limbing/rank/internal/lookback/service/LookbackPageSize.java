package com.limbing.limbing.rank.internal.lookback.service;

/** [INTERNAL] 톺아보기 페이지 크기. 다른 보드와 같이 범위 밖 값은 거부하지 않고 1~50 으로 맞춘다. */
final class LookbackPageSize {

    static final int DEFAULT = 20;
    static final int MAX = 50;

    private LookbackPageSize() {
    }

    static int resolve(Integer requested) {
        if (requested == null) {
            return DEFAULT;
        }
        return Math.clamp(requested, 1, MAX);
    }
}
