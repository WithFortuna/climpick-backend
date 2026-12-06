package com.limbing.limbing.user;

/**
 * 특정 사용자가 다른 사용자의 프로필을 어디까지 볼 수 있는지 (USER-003 ⑧, 수용기준 ④).
 *
 * <p>차단은 비대칭이라 "볼 수 있다/없다" 두 값으로는 표현되지 않는다. 내가 차단한 상대는
 * 차단 목록에서 눌러 들어올 수 있어야 하므로 완전히 감추지 않고 카운트까지는 보여준다.
 */
public enum ProfileVisibility {

    /** 전부 노출. 본인이거나 차단 관계가 없는 활성 사용자. */
    VISIBLE,

    /**
     * 팔로워·팔로잉·기록 수만 노출하고 신원 정보(닉네임·이미지·한줄소개)와 기록 목록은 감춘다.
     * 내가 차단한 상대가 여기 해당한다.
     */
    COUNTS_ONLY,

    /**
     * 존재하지 않는 것으로 취급한다(404, 검색에서도 제외).
     * 나를 차단한 상대와 탈퇴한 사용자가 여기 해당한다.
     */
    HIDDEN;

    public boolean isHidden() {
        return this == HIDDEN;
    }

    public boolean canSeeEveryProfile() {
        return this == VISIBLE;
    }
}
