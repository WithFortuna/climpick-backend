package com.limbing.limbing.rank.internal.util;

import java.time.LocalDate;

/**
 * [INTERNAL] 기록 목록의 키셋 커서. 정렬 {@code climbDate DESC, recordId DESC} (톺아보기 내 점수 상세 RANK-004 ⑦,
 * Personal Best RANK-006 ③).
 *
 * <p>{@code RecordRankCursor} 는 점수를 먼저 비교하는 리더보드 표본 순서라 이 정렬에 쓸 수 없다. 인코딩은 랭크 보드
 * 공통 코덱이며, 해석할 수 없는 커서는 첫 페이지로 취급한다.
 */
public record RecordDateCursor(LocalDate lastClimbDate, Long lastRecordId) {

    private static final String SEPARATOR = ":";

    public static RecordDateCursor first() {
        return new RecordDateCursor(null, null);
    }

    public static String encode(LocalDate lastClimbDate, long lastRecordId) {
        return RankCursor.CursorCodec.encode(lastClimbDate + SEPARATOR + lastRecordId);
    }

    public static RecordDateCursor decode(String encoded) {
        return RankCursor.CursorCodec.decode(encoded).map(raw -> {
            try {
                String[] parts = raw.split(SEPARATOR, -1);
                if (parts.length != 2) {
                    return first();
                }
                return new RecordDateCursor(LocalDate.parse(parts[0]), Long.parseLong(parts[1]));
            } catch (RuntimeException exception) {
                return first();
            }
        }).orElseGet(RecordDateCursor::first);
    }

    /** 이 행이 커서 위치보다 뒤(다음 페이지 쪽)에 오는지. 첫 페이지 커서면 모든 행이 해당한다. */
    public boolean precedes(LocalDate climbDate, Long recordId) {
        if (lastClimbDate == null) {
            return true;
        }
        int byDate = climbDate.compareTo(lastClimbDate);
        return byDate < 0 || (byDate == 0 && recordId < lastRecordId);
    }
}
