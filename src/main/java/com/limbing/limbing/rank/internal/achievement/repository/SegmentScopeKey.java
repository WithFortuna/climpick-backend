package com.limbing.limbing.rank.internal.achievement.repository;

import java.io.Serializable;
import java.util.Comparator;

import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * [INTERNAL] 세그먼트 보드 스코프 = 암장 × 보드 × 기간 × 난이도. {@link SegmentScopeLockJpaEntity} 의 복합 키다.
 *
 * <p>{@code difficultyKey} 는 Champion 이면 짐 난이도 ID, 그 외 보드는 {@link #NO_DIFFICULTY} 다.
 * 정렬 순서는 스코프 잠금의 고정 획득 순서다 — 모든 평가가 같은 순서로 잠가야 교착이 생기지 않는다.
 */
@Getter
@EqualsAndHashCode
@ToString
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SegmentScopeKey implements Serializable, Comparable<SegmentScopeKey> {

    public static final long NO_DIFFICULTY = 0L;

    private static final Comparator<SegmentScopeKey> LOCK_ORDER = Comparator
            .comparing(SegmentScopeKey::getGymId)
            .thenComparing(SegmentScopeKey::getBoard)
            .thenComparing(SegmentScopeKey::getPeriodType)
            .thenComparing(SegmentScopeKey::getPeriodKey)
            .thenComparing(SegmentScopeKey::getDifficultyKey);

    private Long gymId;
    private String board;
    private String periodType;
    private String periodKey;
    private Long difficultyKey;

    private SegmentScopeKey(Long gymId, String board, String periodType, String periodKey, Long difficultyKey) {
        this.gymId = gymId;
        this.board = board;
        this.periodType = periodType;
        this.periodKey = periodKey;
        this.difficultyKey = difficultyKey;
    }

    public static SegmentScopeKey of(Long gymId, String board, String periodType, String periodKey,
            long difficultyKey) {
        return new SegmentScopeKey(gymId, board, periodType, periodKey, difficultyKey);
    }

    @Override
    public int compareTo(SegmentScopeKey other) {
        return LOCK_ORDER.compare(this, other);
    }
}
