package com.limbing.limbing.rank.internal.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("톺아보기 기록 목록 커서")
class RecordDateCursorTest {

    @Test
    @DisplayName("인코딩한 커서를 되읽으면 같은 위치이고 그 뒤 행만 다음 페이지에 든다")
    void shouldRoundTripAndOrderByDateThenId_whenCursorEncoded() {
        // given
        String encoded = RecordDateCursor.encode(LocalDate.parse("2026-08-10"), 50L);

        // when
        RecordDateCursor cursor = RecordDateCursor.decode(encoded);

        // then
        assertThat(cursor).isEqualTo(new RecordDateCursor(LocalDate.parse("2026-08-10"), 50L));
        assertThat(cursor.precedes(LocalDate.parse("2026-08-10"), 49L)).isTrue();
        assertThat(cursor.precedes(LocalDate.parse("2026-08-10"), 50L)).isFalse();
        assertThat(cursor.precedes(LocalDate.parse("2026-08-09"), 99L)).isTrue();
        assertThat(cursor.precedes(LocalDate.parse("2026-08-11"), 1L)).isFalse();
    }

    @Test
    @DisplayName("해석할 수 없는 커서는 첫 페이지로 취급한다")
    void shouldTreatAsFirstPage_whenCursorMalformed() {
        // when
        RecordDateCursor cursor = RecordDateCursor.decode("not-a-cursor!!");

        // then
        assertThat(cursor).isEqualTo(RecordDateCursor.first());
        assertThat(cursor.precedes(LocalDate.parse("2030-01-01"), 1L)).isTrue();
    }
}
