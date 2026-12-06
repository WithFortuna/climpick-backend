package com.limbing.limbing.rank.internal.lookback.service;

import java.util.List;
import java.util.Set;

import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.user.UserAttributeFilter;

/**
 * [INTERNAL] 검증을 마친 톺아보기 필터. 목록과 내 점수 상세가 같은 값으로 같은 모집단을 본다.
 *
 * @param scopeUserIds 범위 모집단. ALL 이면 null(제한 없음)
 * @param filterCodes  캐시 키용 조건 코드(성별·나이·체중·키·리치 순, 미적용은 null)
 * @param summary      적용된 필터의 표시 문자열 (RANK-004 ⑥ filterSummary)
 */
record LookbackCriteria(
        Long viewerId,
        ClimbDateWindow period,
        LookbackScope scope,
        Long crewId,
        Set<Long> scopeUserIds,
        UserAttributeFilter attributeFilter,
        List<String> filterCodes,
        List<String> summary
) {

    private static final String BOARD = "lookback";

    /**
     * 순위는 보는 사람과 무관하므로 같은 필터면 같은 키다. 단 팔로잉 범위는 모집단 자체가 보는 사람마다 달라
     * 보는 사람을, 크루 범위는 크루를 키에 넣는다. 기간은 시작일까지 넣어야 해가 바뀌거나 다른 달을 볼 때 섞이지 않는다.
     */
    String cacheKey() {
        Object scopeOwner = switch (scope) {
            case ALL -> null;
            case CREW -> crewId;
            case FOLLOWING -> viewerId;
        };
        Object[] params = new Object[3 + filterCodes.size()];
        params[0] = period.type() + "@" + period.startInclusive();
        params[1] = scope;
        params[2] = scopeOwner;
        for (int index = 0; index < filterCodes.size(); index++) {
            params[3 + index] = filterCodes.get(index);
        }
        return RankCacheAdapter.key(BOARD, params);
    }
}
