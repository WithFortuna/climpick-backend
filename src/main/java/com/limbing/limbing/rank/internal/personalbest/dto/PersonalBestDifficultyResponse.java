package com.limbing.limbing.rank.internal.personalbest.dto;

import com.limbing.limbing.gym.DifficultyNaming;
import com.limbing.limbing.gym.StandardDifficultyInfo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 암장을 고르면 암장 자체 난이도, 전체 암장이면 통합 난이도다 — 암장마다 난이도 체계가 달라 암장을 넘나들며 비교할 수 있는
 * 축은 통합 난이도뿐이다(리더보드와 같다).
 */
@Schema(description = "난이도. 암장을 고르면 암장 자체 난이도(COLOR·LABEL, 표기는 홈짐 카드·Champion 과 같다), "
        + "전체 암장이면 통합 난이도(STANDARD)")
public record PersonalBestDifficultyResponse(

        @Schema(description = "암장 난이도 ID. STANDARD 면 null", nullable = true, example = "7")
        Long gymDifficultyId,

        @Schema(description = "통합 난이도 ID. STANDARD 일 때만 있고 나머지는 null", nullable = true, example = "6")
        Long standardDifficultyId,

        @Schema(description = "난이도 종류", example = "COLOR", allowableValues = {"COLOR", "LABEL", "STANDARD"})
        String type,

        @Schema(description = "난이도 이름. 색 난이도가 아직 검수되지 않아 색 코드가 없으면 null", nullable = true,
                example = "RED")
        String name,

        @Schema(description = "난이도 색. LABEL·STANDARD 면 null", nullable = true, example = "#FF0000")
        String hexCode,

        @Schema(description = "정렬 순서. 높을수록 어렵다. 암장 난이도면 암장이 정한 순서, STANDARD 면 통합 난이도 점수",
                example = "3")
        int sortOrder
) {

    private static final String STANDARD = "STANDARD";

    public static PersonalBestDifficultyResponse of(Long gymDifficultyId, DifficultyNaming naming, int sortOrder) {
        return new PersonalBestDifficultyResponse(gymDifficultyId, null, naming.type(), naming.name(),
                naming.hexCode(), sortOrder);
    }

    public static PersonalBestDifficultyResponse standard(StandardDifficultyInfo standard) {
        return new PersonalBestDifficultyResponse(null, standard.standardDifficultyId(), STANDARD, standard.name(),
                null, standard.scoreValue());
    }
}
