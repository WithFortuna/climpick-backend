package com.limbing.limbing.rank.internal.segment.service.champion;

import java.util.Comparator;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.rank.internal.segment.repository.SegmentBoardQueryRepository;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentScope;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] Champion 선택 난이도 해석 (RANK-005 ⑦). 상세 목록과 메인이 같은 규칙을 쓴다. */
@Component
@RequiredArgsConstructor
public class ChampionDifficultySelector {

    private final SegmentBoardQueryRepository segmentBoardQueryRepository;

    /** 요청 난이도가 있으면 그것, 없으면 기본 난이도. */
    @Transactional(readOnly = true)
    public Optional<ChampionAxis.Difficulty> select(Long viewerId, SegmentScope scope, ChampionAxis axis,
            Long gymDifficultyId) {
        return gymDifficultyId == null
                ? defaultDifficulty(viewerId, scope, axis)
                : Optional.of(requireAxisDifficulty(axis, gymDifficultyId));
    }

    /**
     * 완등 0건인 난이도라도 이 암장의 확정된 난이도면 빈 보드로 연다(RANK-005 예외 조건). 다른 암장의 것,
     * 검수 대기·비활성, 없는 id 는 축에 없어 거부한다.
     */
    private ChampionAxis.Difficulty requireAxisDifficulty(ChampionAxis axis, Long gymDifficultyId) {
        return axis.find(gymDifficultyId)
                .orElseThrow(() -> new BusinessException(RankErrorType.RANK_INVALID_FILTER));
    }

    /**
     * 내가 이 암장·기간에 완등한 가장 어려운 칩 → 없으면 가장 쉬운 칩. 칩 안에서만 고른다 — 확정되지 않은
     * 난이도의 완등은 축에 없으므로 기본값이 될 수 없다.
     */
    private Optional<ChampionAxis.Difficulty> defaultDifficulty(Long viewerId, SegmentScope scope,
            ChampionAxis axis) {
        if (axis.chips().isEmpty()) {
            return Optional.empty();
        }
        Set<Long> myCompletedDifficultyIds = Set.copyOf(segmentBoardQueryRepository.findCompletedDifficultyIds(
                scope.gymId(), scope.window(), viewerId));
        return axis.chips().stream()
                .filter(chip -> myCompletedDifficultyIds.contains(chip.gymDifficultyId()))
                .max(Comparator.comparingInt(ChampionAxis.Difficulty::sortOrder)
                        .thenComparing(ChampionAxis.Difficulty::gymDifficultyId))
                .or(() -> Optional.of(axis.chips().getFirst()));
    }
}
