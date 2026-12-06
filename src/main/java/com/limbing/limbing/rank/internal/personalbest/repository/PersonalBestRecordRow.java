package com.limbing.limbing.rank.internal.personalbest.repository;

import java.time.LocalDate;

/** [INTERNAL] Personal Best 모집단의 기록 한 건 (RANK-006 ①). */
public record PersonalBestRecordRow(
        Long recordId,
        Long gymId,
        Long gymDifficultyId,
        Long gymHoldColorId,
        LocalDate climbDate,
        String videoUrl,
        String thumbnailUrl,
        String content
) {
}
