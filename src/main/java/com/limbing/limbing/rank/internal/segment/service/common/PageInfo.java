package com.limbing.limbing.rank.internal.segment.service.common;

/**
 * [INTERNAL] 커서 페이지의 위치 정보. 응답에 행과 함께 그대로 싣는다.
 *
 * @param nextCursor 다음 페이지 커서. 마지막 페이지면 null
 * @param total      모집단 인원
 */
public record PageInfo(String nextCursor, boolean hasNext, long total) {
}
