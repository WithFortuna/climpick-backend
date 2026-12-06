package com.limbing.limbing.user;

/**
 * 팔로워/팔로잉 수 PUBLIC DTO.
 *
 * <p>다른 모듈(예: Record)이 프로필 성격의 응답에 팔로우 수를 노출할 때 사용한다.
 */
public record FollowCountResponse(long followerCount, long followingCount) {
}
