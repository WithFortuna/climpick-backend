package com.limbing.limbing.rank.internal.rating.domain;

import java.time.LocalDate;

import com.limbing.limbing.gym.StandardDifficultyInfo;

/**
 * [INTERNAL] 통합 난이도로 환산된 레이팅 표본 한 건. 미매핑 기록은 표본이 되지 못해 이 타입으로 오지 않는다.
 *
 * <p>리더보드 내 점수 상세(RANK-003 ⑤)가 레이팅과 같은 표본을 보여 줘야 해서 패키지 밖으로 연다.
 */
public record RatingSample(
        long recordId,
        Long gymId,
        Long gymDifficultyId,
        LocalDate climbDate,
        StandardDifficultyInfo standardDifficulty
) {

    public int scoreValue() {
        return standardDifficulty.scoreValue();
    }
}
