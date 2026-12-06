package com.limbing.limbing.user;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * 사용자의 레이팅·티어 조회 PUBLIC API (USER-003 ⑱ⓐ, HISTORY-008). <b>구현은 rank 모듈이 한다.</b>
 *
 * <p>[의존성 역전] 레이팅은 rank 가 계산·보관하지만 프로필(user)과 클라이밍 카드(record)가 보여 줘야 한다.
 * rank 가 이미 user·record 를 참조하므로, 계약을 user 에 두고 rank 가 구현해 모듈 순환을 피한다.
 */
public interface UserRatingApi {

    /** 레이팅과 티어를 함께 준다. 산출된 적이 없으면 {@link UserRatingInfo#unrated()} 다. */
    UserRatingInfo getRating(Long userId);

    /** 현재 티어와 레이팅. 레이팅이 아직 산출되지 않은(언랭크) 사용자는 empty. */
    Optional<UserTierInfo> getTier(Long userId);

    /** {@link #getTier} 의 일괄 조회. 언랭크 사용자는 결과 맵에 없다. */
    Map<Long, UserTierInfo> getTiers(Collection<Long> userIds);
}
