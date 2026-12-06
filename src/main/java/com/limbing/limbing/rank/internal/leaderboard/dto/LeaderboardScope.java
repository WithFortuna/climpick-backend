package com.limbing.limbing.rank.internal.leaderboard.dto;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.rank.internal.exception.RankErrorType;

/** 리더보드 탭 (RANK-003 ②③). */
public enum LeaderboardScope {
    /** 레이팅이 산출된 전원. */
    ALL,
    /** 내 티어 구간 {@code [티어 하한, 다음 티어 하한)} 안의 사람(디비전 무관). */
    SAME_TIER;

    /**
     * 문자열로 받아 여기서 해석한다. 잘못된 값은 다른 랭크 보드와 같은 {@code RANK_INVALID_FILTER} 로 거절한다 —
     * enum 으로 바인딩하면 전역 핸들러의 일반 400 코드가 나가 보드마다 코드가 달라진다.
     */
    public static LeaderboardScope parse(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
    }
}
