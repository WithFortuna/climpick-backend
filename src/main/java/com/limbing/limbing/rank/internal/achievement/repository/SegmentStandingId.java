package com.limbing.limbing.rank.internal.achievement.repository;

import java.io.Serializable;

import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** [INTERNAL] {@link SegmentStandingJpaEntity} 의 복합 키 = 스코프 + 사용자. */
@Getter
@EqualsAndHashCode
@ToString
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SegmentStandingId implements Serializable {

    private Long gymId;
    private String board;
    private String periodType;
    private String periodKey;
    private Long difficultyKey;
    private Long userId;

    private SegmentStandingId(SegmentScopeKey scope, Long userId) {
        this.gymId = scope.getGymId();
        this.board = scope.getBoard();
        this.periodType = scope.getPeriodType();
        this.periodKey = scope.getPeriodKey();
        this.difficultyKey = scope.getDifficultyKey();
        this.userId = userId;
    }

    public static SegmentStandingId of(SegmentScopeKey scope, Long userId) {
        return new SegmentStandingId(scope, userId);
    }
}
