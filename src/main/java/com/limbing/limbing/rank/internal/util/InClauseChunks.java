package com.limbing.limbing.rank.internal.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * [INTERNAL] IN 목록을 1,000 개 단위로 나눈다. user 모듈의 같은 유틸은 {@code internal} 이라 가져다 쓸 수 없다.
 *
 * <p>랭크 보드는 모집단 전체(수만 명)의 ID 를 한 번에 넘길 수 있다. 한 문장의 IN 목록이 커지면 MySQL 이 범위
 * 최적화를 포기하고({@code range_optimizer_max_mem_size}) 풀 스캔으로 떨어지거나 패킷 한도에 걸리므로 잘라 보낸다.
 * 중복은 먼저 걷어 낸다 — 같은 ID 가 두 조각에 들어가면 조각별 결과를 합칠 때 행이 겹친다.
 */
public final class InClauseChunks {

    public static final int CHUNK_SIZE = 1_000;

    private InClauseChunks() {
    }

    public static <T> List<List<T>> split(Collection<T> values) {
        List<T> distinct = List.copyOf(new LinkedHashSet<>(values));
        List<List<T>> chunks = new ArrayList<>((distinct.size() + CHUNK_SIZE - 1) / CHUNK_SIZE);
        for (int from = 0; from < distinct.size(); from += CHUNK_SIZE) {
            chunks.add(distinct.subList(from, Math.min(from + CHUNK_SIZE, distinct.size())));
        }
        return chunks;
    }
}
