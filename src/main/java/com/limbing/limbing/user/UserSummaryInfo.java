package com.limbing.limbing.user;

/** 랭킹 행에 싣는 사용자 신원 PUBLIC DTO. {@code homeGymId} 는 사용자가 지정한 값이며 없으면 null 이다. */
public record UserSummaryInfo(Long userId, String nickname, String profileUrl, Long homeGymId) {
}
