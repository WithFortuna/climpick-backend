package com.limbing.limbing.rank.internal.exception;

import org.springframework.http.HttpStatus;

import com.limbing.limbing.common.exception.ErrorType;

/**
 * [INTERNAL] 랭크 보드 에러 코드 (RANK-003/004/005).
 *
 * <p>{@code USER_NOT_FOUND} 는 user 모듈의 {@code UserErrorType} 과 같은 코드 문자열이다 — 리더보드가 user 모듈에서
 * 옮겨 오며 이미 합의된 응답 코드를 유지한다.
 */
public enum RankErrorType implements ErrorType {

    RANK_UNRANKED(
        HttpStatus.BAD_REQUEST,
        "RANK_UNRANKED",
        "Unranked users have no rank on this board"
    ),
    RANK_FUTURE_PERIOD(
        HttpStatus.BAD_REQUEST,
        "RANK_FUTURE_PERIOD",
        "Ranks for a future period cannot be queried"
    ),
    RANK_INVALID_FILTER(
        HttpStatus.BAD_REQUEST,
        "RANK_INVALID_FILTER",
        "Unknown or inconsistent rank filter"
    ),
    RANK_CREW_FORBIDDEN(
        HttpStatus.FORBIDDEN,
        "RANK_CREW_FORBIDDEN",
        "Only active members can view the crew ranking"
    ),
    RANK_GYM_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "RANK_GYM_NOT_FOUND",
        "Gym not found"
    ),
    RANK_GYM_UNMAPPED(
        HttpStatus.BAD_REQUEST,
        "RANK_GYM_UNMAPPED",
        "This gym's difficulties are not mapped to standard difficulties"
    ),
    USER_NOT_FOUND(
        HttpStatus.NOT_FOUND,
        "USER_NOT_FOUND",
        "User not found"
    ),
    RANK_RECALCULATION_IN_PROGRESS(
        HttpStatus.CONFLICT,
        "RANK_RECALCULATION_IN_PROGRESS",
        "A full rating recalculation is already queued"
    )
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;

    RankErrorType(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }
}
