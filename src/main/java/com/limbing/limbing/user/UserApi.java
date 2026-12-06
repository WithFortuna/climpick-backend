package com.limbing.limbing.user;

import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * User 모듈의 PUBLIC API 인터페이스.
 *
 * [핵심 개념] 다른 모듈(예: Property)이 User 정보가 필요할 때,
 * User 엔티티를 직접 참조하지 않고 이 인터페이스를 통해 "동기 호출"한다.
 * → 모듈 간 결합도를 인터페이스 수준으로 낮춤
 */
public interface UserApi {

    List<Long> getBlockedUserIds(Long blockerId);

    /** 두 사용자 사이에 어느 방향이든 차단 관계가 있는지 확인한다. */
    boolean isBlockedBetween(Long userIdA, Long userIdB);

    List<Long> getFolloweeUserIds(Long followerId);

    /** 후보 사용자들 중 viewerId가 팔로우 중인 사용자 ID만 조회한다. */
    List<Long> getFollowedUserIds(Long viewerId, Collection<Long> candidateUserIds);

    List<UserResponse> getUsersByIds(List<Long> userIds);

    /**
     * viewerId 가 targetUserId 의 프로필을 어디까지 볼 수 있는지 (USER-003 ⑧, 수용기준 ④).
     * 프로필 조회와 프로필 영상 목록이 같은 판정을 쓴다.
     */
    ProfileVisibility getProfileVisibility(Long viewerId, Long targetUserId);


    /** 사용자의 팔로워 수(나를 팔로우)와 팔로잉 수(내가 팔로우)를 조회한다. */
    FollowCountResponse getFollowCounts(Long userId);

    /**
     * 사용자 기준 지역. <b>"어느 날짜·어느 주에 속하는가" 를 판정할 때만</b> 쓴다.
     *
     * <p>기록의 날짜에는 관여하지 않는다 — {@code climb_date} 는 기록이 만들어진 지역의 날짜를
     * 이미 들고 있어서, 이 값을 바꿔도 과거 기록의 날짜는 움직이지 않는다. 여행지에서 남긴 등반이
     * 귀국 후에 다른 날로 보이면 안 되기 때문이다.
     *
     * <p>값이 없거나 해석할 수 없으면 {@code Asia/Seoul} 로 떨어진다. 통계 조회 경로에서 불리므로
     * 예외를 던지면 화면이 통째로 죽는데, 기준 지역을 잘못 잡는 것보다 나쁜 결과다.
     */
    ZoneId getTimeZone(Long userId);

    /**
     * 사용자가 고른 표시 언어. 사용자가 저장한 BCP-47 태그 원문이다(ko-KR 등). 미설정이면 empty 다.
     *
     * <p>서버 지원 언어로 접지 않는다 — 접는 일과 미설정 시의 폴백(요청 언어, 기본 언어)은 쓰는 쪽이 정한다.
     */
    Optional<String> getLanguageTag(Long userId);

    /**
     * 사용자가 지정한 홈짐 (USER-008). 미지정이면 empty.
     *
     * <p>활성 여부는 판정하지 않는다 — 지정 당시 활성이었어도 이후 비활성화될 수 있고, 그때
     * 어떻게 폴백할지는 카드를 그리는 쪽의 규칙이다.
     */
    Optional<Long> getHomeGymId(Long userId);

    /**
     * 사용자가 프로필에 입력한 키·리치. 사용자 행이 없으면 empty, 입력하지 않은 값은 null 이다.
     *
     * <p>계정 상태는 보지 않는다 — 파기된 계정은 두 값이 이미 지워져 있다.
     */
    Optional<UserBodyInfo> getBodyInfo(Long userId);

    /** ACTIVE 계정이면 true. 없거나 탈퇴(DELETED)·정지·파기 상태면 false. */
    boolean isActive(Long userId);

    /** 후보 중 ACTIVE 인 사용자 ID (10.1 ⑥ 모집단 거르기). 신원 정보 없이 ID 만 필요할 때 쓴다. */
    Set<Long> getActiveUserIds(Collection<Long> candidateUserIds);

    /**
     * 콘텐츠를 노출하면 안 되는 사용자(정지·탈퇴·파기 중) ID. 피드·검색에서 작성자를 거를 때 쓴다.
     *
     * <p>파기 완료(PURGED)는 콘텐츠가 이미 물리 삭제돼 거를 대상이 없으므로 제외한다 — 포함하면 누적만 되어 집합이 계속 커진다.
     */
    Set<Long> getInactiveUserIds();

    /** 랭킹 행의 신원 정보. 탈퇴·파기 등 ACTIVE 가 아닌 사용자는 결과에서 빠진다(10.1 ⑥). */
    List<UserSummaryInfo> getActiveUserSummaries(Collection<Long> userIds);

    /** 내가 차단한 사용자와 나를 차단한 사용자 전부 (랭킹 행 신원 마스킹용, 10.1 ⑦). */
    Set<Long> getBlockedUserIdsEitherDirection(Long userId);

    /**
     * 후보 중 조건 필터를 모두 만족하는 ACTIVE 사용자 (RANK-004 ④⑤).
     *
     * <p>조건이 켜졌는데 그 속성이 NULL 인 사용자는 뺀다 — 구간을 알 수 없는 사람을 어느 구간에도 넣지 않는다.
     *
     * @param candidateUserIds null 이면 전체 ACTIVE 사용자가 후보다. 빈 컬렉션이면 결과도 비어 있다
     */
    Set<Long> filterUserIdsByAttributes(Collection<Long> candidateUserIds, UserAttributeFilter filter);

    /** 켜진 조건마다 이 사용자의 해당 속성이 입력돼 있는지. 값이 구간에 드는지는 보지 않는다. */
    boolean hasAttributesFor(Long userId, UserAttributeFilter filter);
}
