package com.limbing.limbing.user;

import java.math.BigDecimal;
import java.util.List;

/**
 * 레이팅 저장값과 티어 PUBLIC DTO (USER-003 ⑱ⓐ, HISTORY-008).
 *
 * @param score          아직 산출된 적이 없으면 null
 * @param sampleCount    {@code min(6개월 창의 영상 있는 완등 기록 수, 200)}. 0 이면 저표본 게이트 미달이다
 * @param unmappedGymIds 통합 난이도 미매핑이라 레이팅에서 빠진 기록이 속한 암장. 없으면 빈 목록
 * @param tier           언랭크면 null. 레이팅 미산출 판정과 같은 곳(rank)에서 함께 정해 두 값이 어긋나지 않는다
 */
public record UserRatingInfo(
        BigDecimal score,
        int sampleCount,
        List<Long> unmappedGymIds,
        UserTierInfo tier
) {

    public UserRatingInfo {
        unmappedGymIds = unmappedGymIds == null ? List.of() : List.copyOf(unmappedGymIds);
    }

    public static UserRatingInfo unrated() {
        return new UserRatingInfo(null, 0, List.of(), null);
    }

    public boolean hasUnmappedRecords() {
        return !unmappedGymIds.isEmpty();
    }
}
