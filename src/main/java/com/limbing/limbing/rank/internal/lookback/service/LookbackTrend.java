package com.limbing.limbing.rank.internal.lookback.service;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.limbing.limbing.rank.internal.lookback.dto.LookbackTrendBucketResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackTrendResponse;

/** [INTERNAL] 점수 추이 구간 만들기 (RANK-004 ⑦). */
final class LookbackTrend {

    /** 한 해(윤년)의 일수. 일 단위 전체 기간처럼 구간이 끝없이 길어지는 것을 막는다(HISTORY-004 ⑱). */
    static final int MAX_BUCKETS = 366;

    private LookbackTrend() {
    }

    /**
     * 첫 표본 구간부터 마지막 표본 구간까지 빈 구간 없이 잇는다. 넘치면 최근 {@link #MAX_BUCKETS} 개만 남긴다 —
     * 뒤에서부터 채우므로 잘려 나간 오래된 구간의 점수는 어느 구간에도 들어가지 않는다.
     *
     * @param scoreByDate 등반일별 배점 합
     */
    static LookbackTrendResponse build(LookbackTrendUnit unit, Map<LocalDate, Long> scoreByDate) {
        if (scoreByDate.isEmpty()) {
            return new LookbackTrendResponse(unit.name(), List.of(), false);
        }
        Map<LocalDate, Long> scoreByBucket = new HashMap<>();
        scoreByDate.forEach((date, score) -> scoreByBucket.merge(unit.bucketOf(date), score, Long::sum));
        LocalDate first = unit.bucketOf(Collections.min(scoreByDate.keySet()));
        LocalDate last = unit.bucketOf(Collections.max(scoreByDate.keySet()));

        Deque<LookbackTrendBucketResponse> buckets = new ArrayDeque<>();
        LocalDate bucket = last;
        while (!bucket.isBefore(first) && buckets.size() < MAX_BUCKETS) {
            buckets.addFirst(new LookbackTrendBucketResponse(unit.labelOf(bucket),
                    scoreByBucket.getOrDefault(bucket, 0L)));
            bucket = unit.previousBucket(bucket);
        }
        boolean truncated = !bucket.isBefore(first);
        return new LookbackTrendResponse(unit.name(), List.copyOf(buckets), truncated);
    }
}
