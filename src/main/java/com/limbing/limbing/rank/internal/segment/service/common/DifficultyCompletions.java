package com.limbing.limbing.rank.internal.segment.service.common;

import java.util.List;

import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;

/** [INTERNAL] 암장 × 기간의 (사용자, 암장 난이도) 별 완등 건수. KOG 와 Champion 칩이 같은 집계를 나눠 쓴다. */
public record DifficultyCompletions(List<UserDifficultyCompletionRow> rows) {
}
