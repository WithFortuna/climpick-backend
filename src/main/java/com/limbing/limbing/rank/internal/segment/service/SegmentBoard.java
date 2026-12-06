package com.limbing.limbing.rank.internal.segment.service;

/**
 * [INTERNAL] 세그먼트 보드 종류 (RANK-005). 이름은 {@code rank_segment_standings.board} 에 그대로 저장된다.
 *
 * <p>{@code code} 는 성취 occurrenceKey 에 들어가는 한 글자 약어다 — 알림 dedup 키 길이(120자) 안에 넣기 위해 줄인다.
 */
public enum SegmentBoard {
    KOG('K'),
    PACE_PUSHER('P'),
    CHAMPION('C');

    private final char code;

    SegmentBoard(char code) {
        this.code = code;
    }

    public char code() {
        return code;
    }
}
