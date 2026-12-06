package com.limbing.limbing.rank.internal.lookback.dto;

import com.limbing.limbing.rank.internal.support.RankRatingResponse;
import com.limbing.limbing.rank.internal.support.RankTierResponse;

import io.swagger.v3.oas.annotations.media.Schema;

/** [INTERNAL] 톺아보기 내 점수 카드. */
@Schema(description = "내 점수 카드. rank 가 null 이면 이 필터의 순위에 내가 없다")
public record LookbackMeResponse(
        @Schema(description = "내 사용자 ID", example = "42")
        Long userId,
        @Schema(description = "닉네임", example = "볼더러")
        String nickname,
        @Schema(description = "프로필 이미지 URL", nullable = true)
        String profileUrl,
        @Schema(description = "홈짐 이름. 지정 홈짐이 활성이면 그것, 아니면 완등 기록이 가장 많은 활성 암장(USER-008 ②, 프로필 홈짐과 같은 규칙). 둘 다 없으면 null", nullable = true)
        String homeGymName,
        @Schema(description = "티어 배지(프로필 레이팅 기준). 언랭크면 null", nullable = true)
        RankTierResponse tier,
        @Schema(description = "선택한 기간의 내 레이팅. 조건 때문에 순위에서 빠져도 값은 보인다")
        RankRatingResponse rating,
        @Schema(description = "이 필터 모집단에서의 내 순위. 순위에 없으면 null", example = "12", nullable = true)
        Long rank,
        @Schema(description = """
                rank 가 null 인 이유. rank 가 있으면 null.
                MISSING_ATTRIBUTE=켜진 조건의 내 프로필 속성 미입력(입력 유도),
                OUT_OF_FILTER=내 속성이 선택한 구간 밖(예: 30대가 20대 조건 조회),
                UNRANKED=기간 안 표본 없음. 앞의 것부터 판정한다""",
                example = "MISSING_ATTRIBUTE", nullable = true)
        LookbackExcludedReason excludedReason
) {
}
