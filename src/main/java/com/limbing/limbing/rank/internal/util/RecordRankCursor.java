package com.limbing.limbing.rank.internal.util;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * [INTERNAL] 내 점수 상세의 기록 목록 키셋 커서. 정렬 {@code score DESC, climbDate DESC, recordId DESC}
 * (레이팅 표본 선택 규칙과 같은 순서)의 마지막 행 위치를 인코딩한다.
 */
public record RecordRankCursor(BigDecimal lastScore, LocalDate lastClimbDate, Long lastRecordId) {

    private static final String SEPARATOR = ":";

    public static RecordRankCursor first() {
        return new RecordRankCursor(null, null, null);
    }

    public static String encode(BigDecimal lastScore, LocalDate lastClimbDate, long lastRecordId) {
        return RankCursor.CursorCodec.encode(
                lastScore.toPlainString() + SEPARATOR + lastClimbDate + SEPARATOR + lastRecordId);
    }

    public static Optional<RecordRankCursor> decode(String encoded) {
        return RankCursor.CursorCodec.decode(encoded).flatMap(raw -> {
            try {
                String[] parts = raw.split(SEPARATOR, -1);
                if (parts.length != 3) {
                    return Optional.empty();
                }
                return Optional.of(new RecordRankCursor(
                        new BigDecimal(parts[0]), LocalDate.parse(parts[1]), Long.parseLong(parts[2])));
            } catch (RuntimeException exception) {
                return Optional.empty();
            }
        });
    }

    public boolean isFirst() {
        return lastScore == null;
    }

    /** 이 행이 커서 위치보다 뒤(다음 페이지 쪽)에 오는지. 첫 페이지 커서면 모든 행이 해당한다. */
    public boolean precedes(BigDecimal score, LocalDate climbDate, Long recordId) {
        if (isFirst()) {
            return true;
        }
        int byScore = score.compareTo(lastScore);
        if (byScore != 0) {
            return byScore < 0;
        }
        int byDate = climbDate.compareTo(lastClimbDate);
        if (byDate != 0) {
            return byDate < 0;
        }
        return recordId < lastRecordId;
    }
}
