package com.limbing.limbing.rank.internal.segment.service.common;

import java.math.BigDecimal;
import java.util.List;

import com.limbing.limbing.rank.internal.util.Ranking;

/**
 * [INTERNAL] 세그먼트 보드에서 순위를 다투는 한 사용자의 집계. 순위를 매길 점수와, 순위가 붙은 뒤 보드 한 줄로
 * 바뀌는 법을 안다.
 *
 * @param <S> 이 보드의 한 줄
 */
public interface BoardEntry<S extends SegmentStanding> {

    Long userId();

    /** 정렬 키. 높을수록 앞선다. */
    BigDecimal score();

    S toStanding(long rank);

    /** 점수 내림차순, 동점은 같은 순위로 매기고 다음 순위를 건너뛴다(SQL {@code RANK()}, 1·2·2·4). */
    static <E extends BoardEntry<S>, S extends SegmentStanding> List<S> rankByScore(List<E> entries) {
        return Ranking.rank(entries, BoardEntry::userId, BoardEntry::score).stream()
                .map(ranked -> ranked.item().toStanding(ranked.rank()))
                .toList();
    }
}
