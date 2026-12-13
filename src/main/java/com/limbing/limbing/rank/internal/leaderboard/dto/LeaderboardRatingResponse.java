package com.limbing.limbing.rank.internal.leaderboard.dto;

import java.math.BigDecimal;

import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 리더보드 레이팅 (RANK-003). 목록 행과 점수 상세가 함께 쓴다. 프로필 레이팅({@code UserRatingResponse})과 같은
 * 저장값이며 미매핑 암장 안내 필드만 뺐다.
 */
@Schema(description = "레이팅. 값은 프로필·리더보드 목록과 같은 저장값이다")
public record LeaderboardRatingResponse(

        @Schema(description = "산출 여부. 영상 있는 완등이 1건 미만이면 false 이고 value 는 null 이다. "
                + "점수 상세에서는 순위·추이·기록 목록도 비어 있다", example = "true")
        boolean available,

        @Schema(description = "레이팅 저장값. available 이 false 면 null", example = "428.6")
        BigDecimal value,

        @Schema(description = "레이팅 1항에 반영된 영상 있는 완등 기록 수. 점수 상세에서는 records 목록 전체 길이와 같다. "
                + "maxSampleSize 를 넘지 않는다", example = "137")
        int sampleCount,

        @Schema(description = "반영 상한", example = "200")
        int maxSampleSize
) {

    /** 언랭크 판정은 {@code TierResolver.resolve} 와 같은 조건이다 — 어긋나면 티어 없이 레이팅만 나간다. */
    public static LeaderboardRatingResponse of(BigDecimal ratingScore, int ratingSampleCount) {
        if (ratingSampleCount < 1 || ratingScore == null) {
            return new LeaderboardRatingResponse(false, null, 0, RatingFormula.MAX_SAMPLE_SIZE);
        }
        return new LeaderboardRatingResponse(true, ratingScore, ratingSampleCount, RatingFormula.MAX_SAMPLE_SIZE);
    }
}
