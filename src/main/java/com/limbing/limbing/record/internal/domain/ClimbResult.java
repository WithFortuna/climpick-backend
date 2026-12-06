package com.limbing.limbing.record.internal.domain;

/**
 * [INTERNAL] 등반 결과. 업로드 1차 등록 시 클라이언트가 전달한다.
 */
public enum ClimbResult {

    /** 완등(성공). */
    SUCCESS,

    /** 실패(시도). */
    FAIL
}
