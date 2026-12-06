package com.limbing.limbing.rank.internal.segment.service;

import java.util.List;

/** [INTERNAL] 전체 순위 위의 커서 페이지 한 장. */
record SegmentPage<S extends SegmentStanding>(List<S> standings, String nextCursor, boolean hasNext, long total) {
}
