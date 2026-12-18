package com.limbing.limbing.rank.internal.segment.service.champion;

import java.util.List;
import java.util.Optional;

/**
 * [INTERNAL] Champion 난이도 축 (RANK-005 ⑦).
 *
 * @param difficulties 암장의 확정된 난이도 전부. 요청한 난이도가 이 암장 것인지 판정한다
 * @param chips        그중 기간 내 완등이 1건 이상인 난이도. {@code sortOrder} 오름차순(쉬운 것부터)
 */
public record ChampionAxis(List<Difficulty> difficulties, List<Difficulty> chips) {

    public record Difficulty(Long gymDifficultyId, String type, String name, String hexCode, int sortOrder) {
    }

    public Optional<Difficulty> find(Long gymDifficultyId) {
        return difficulties.stream().filter(difficulty -> difficulty.gymDifficultyId().equals(gymDifficultyId))
                .findFirst();
    }
}
