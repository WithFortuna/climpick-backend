package com.limbing.limbing.user;

/** 사용자가 프로필에 입력한 신체 정보 PUBLIC DTO. 입력하지 않은 값은 null 이다. */
public record UserBodyInfo(Integer heightCm, Integer reachCm) {
}
