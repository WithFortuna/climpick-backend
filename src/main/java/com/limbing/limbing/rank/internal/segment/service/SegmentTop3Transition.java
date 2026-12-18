package com.limbing.limbing.rank.internal.segment.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentStanding;

/**
 * [INTERNAL] 한 보드에서 평가 대상 사용자의 TOP3 진입과, 이미 TOP3 로 표시된 사용자의 이탈을 가른다 (RANK-008 C).
 *
 * <p>진입은 평가 대상 본인만 판정한다 — 다른 사용자의 진입 알림은 그 사람이 기록을 공개할 때 낸다. 이탈은 플래그가
 * 켜진 사용자 전원을 본다. 공동 3위 둘이 한꺼번에 밀려도 둘 다 내려야 다음 진입을 다시 알릴 수 있다.
 *
 * @param enteredRank    평가 대상이 이번에 TOP3 에 들어왔으면 그 순위(동순위 포함), 아니면 null
 * @param droppedUserIds 플래그가 켜져 있지만 지금 순위가 3 밖이거나 순위에 없는 사용자
 */
public record SegmentTop3Transition(Long enteredRank, Set<Long> droppedUserIds) {

    public static final long TOP_RANK_LIMIT = 3;

    public SegmentTop3Transition {
        droppedUserIds = Set.copyOf(droppedUserIds);
    }

    /**
     * @param standings       지금 순위. {@code rank} 는 RANK 의미(1·2·2·4)다
     * @param flaggedUserIds  이 보드에서 {@code in_top3 = true} 인 사용자
     */
    public static SegmentTop3Transition evaluate(Long userId, List<? extends SegmentStanding> standings,
            Collection<Long> flaggedUserIds) {
        Map<Long, Long> rankByUser = new HashMap<>();
        standings.forEach(standing -> rankByUser.put(standing.userId(), standing.rank()));

        Long myRank = rankByUser.get(userId);
        Long enteredRank = isTop3(myRank) && !flaggedUserIds.contains(userId) ? myRank : null;
        Set<Long> dropped = flaggedUserIds.stream()
                .filter(flagged -> !isTop3(rankByUser.get(flagged)))
                .collect(Collectors.toSet());
        return new SegmentTop3Transition(enteredRank, dropped);
    }

    public boolean entered() {
        return enteredRank != null;
    }

    private static boolean isTop3(Long rank) {
        return rank != null && rank <= TOP_RANK_LIMIT;
    }
}
