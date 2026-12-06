package com.limbing.limbing.rank.internal.achievement.domain;

import java.time.LocalDate;

/**
 * [DOMAIN] 전체 기간·활성 암장 영상 완등의 통합 난이도 최고값과 그 기록 (RANK-008 D).
 *
 * <p>같은 최고값 기록이 여럿이면 어느 기록을 딥링크로 쓸지는 판독기가 정한다. 판정은 {@code scoreValue} 만 본다.
 */
public record PersonalBestScore(
        int scoreValue,
        Long standardDifficultyId,
        String difficultyName,
        Long recordId,
        LocalDate climbDate
) {
}
