package com.limbing.limbing.rank.internal.leaderboard.service;

import java.util.function.Supplier;

/** 리더보드 첫 페이지 캐시 (RANK-003 ⑧). 캐시가 실패해도 {@code loader} 결과로 응답한다. */
public interface LeaderboardCachePort {

    <T> T getOrLoad(String key, Class<T> type, Supplier<T> loader);
}
