package com.limbing.limbing.rank.internal.lookback.service;

import java.util.List;
import java.util.Optional;

/** [INTERNAL] 한 필터의 전체 순위 ({@code rating DESC, userId ASC}). 보는 사람과 무관해 캐시 단위가 된다. */
public record LookbackRanking(List<LookbackEntry> entries) {

    public LookbackRanking {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }

    static LookbackRanking none() {
        return new LookbackRanking(List.of());
    }

    Optional<LookbackEntry> entryOf(Long userId) {
        return entries.stream().filter(entry -> entry.userId().equals(userId)).findFirst();
    }
}
