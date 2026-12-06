package com.limbing.limbing.rank.internal.segment.dto;

import com.limbing.limbing.user.UserSummaryInfo;

/**
 * [INTERNAL] 세그먼트 보드 행의 신원. 차단 관계(어느 방향이든)면 닉네임·프로필 이미지를 가린다(10.1 ⑦).
 * 순위·점수는 가리지 않는다.
 */
public record SegmentIdentity(String nickname, String profileUrl, boolean blocked) {

    public static SegmentIdentity of(UserSummaryInfo summary, boolean blocked) {
        return blocked
                ? new SegmentIdentity(null, null, true)
                : new SegmentIdentity(summary.nickname(), summary.profileUrl(), false);
    }
}
