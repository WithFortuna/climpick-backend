package com.limbing.limbing.rank.internal.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("RankCursor 단위 테스트")
class RankCursorTest {

    @Test
    @DisplayName("인코딩한 커서를 디코딩하면 같은 위치가 나온다")
    void shouldRoundTrip_whenEncodedAndDecoded() {
        // given
        String encoded = RankCursor.encode(new BigDecimal("1234.5"), 42L);

        // when
        Optional<RankCursor> decoded = RankCursor.decode(encoded);

        // then
        assertThat(decoded).contains(new RankCursor(new BigDecimal("1234.5"), 42L));
        assertThat(encoded).doesNotContain("=", "+", "/");
    }

    @Test
    @DisplayName("큰 점수도 지수 표기 없이 인코딩된다")
    void shouldEncodePlainNumber_whenScoreHasExponentForm() {
        // given
        BigDecimal score = new BigDecimal("1E+3");

        // when
        RankCursor decoded = RankCursor.decode(RankCursor.encode(score, 1L)).orElseThrow();

        // then
        assertThat(decoded.lastScore()).isEqualByComparingTo("1000");
    }

    @Test
    @DisplayName("해석할 수 없는 커서는 비어 있다")
    void shouldReturnEmpty_whenCursorMalformed() {
        // when & then
        assertThat(RankCursor.decode("not-a-cursor!!")).isEmpty();
        assertThat(RankCursor.decode(RecordRankCursor.encode(BigDecimal.ONE, LocalDate.of(2026, 1, 1), 1L)))
                .isEmpty();
        assertThat(RankCursor.decode(null)).isEmpty();
        assertThat(RankCursor.decode(" ")).isEmpty();
    }

    @Test
    @DisplayName("커서 뒤의 행은 점수가 더 낮거나, 같은 점수에서 사용자 ID 가 더 큰 행이다")
    void shouldAdmitOnlyFollowingRows_whenCursorGiven() {
        // given
        RankCursor cursor = new RankCursor(new BigDecimal("90.0"), 20L);

        // when & then
        assertThat(cursor.precedes(new BigDecimal("89.9"), 1L)).isTrue();
        assertThat(cursor.precedes(new BigDecimal("90.00"), 21L)).isTrue();
        assertThat(cursor.precedes(new BigDecimal("90.0"), 20L)).isFalse();
        assertThat(cursor.precedes(new BigDecimal("90.0"), 19L)).isFalse();
        assertThat(cursor.precedes(new BigDecimal("90.1"), 99L)).isFalse();
        assertThat(RankCursor.first().precedes(new BigDecimal("999.9"), 1L)).isTrue();
    }

    @Test
    @DisplayName("기록 커서도 인코딩·디코딩이 왕복된다")
    void shouldRoundTrip_whenRecordCursorEncoded() {
        // given
        String encoded = RecordRankCursor.encode(new BigDecimal("310"), LocalDate.of(2026, 9, 1), 77L);

        // when
        Optional<RecordRankCursor> decoded = RecordRankCursor.decode(encoded);

        // then
        assertThat(decoded).contains(new RecordRankCursor(new BigDecimal("310"), LocalDate.of(2026, 9, 1), 77L));
        assertThat(RecordRankCursor.decode(RankCursor.encode(BigDecimal.ONE, 1L))).isEmpty();
    }

    @Test
    @DisplayName("기록 커서 뒤의 행은 점수 → 등반일 → 기록 ID 내림차순으로 뒤에 오는 행이다")
    void shouldAdmitOnlyFollowingRecords_whenRecordCursorGiven() {
        // given
        LocalDate date = LocalDate.of(2026, 9, 10);
        RecordRankCursor cursor = new RecordRankCursor(new BigDecimal("300"), date, 50L);

        // when & then
        assertThat(cursor.precedes(new BigDecimal("299"), date.plusDays(5), 999L)).isTrue();
        assertThat(cursor.precedes(new BigDecimal("300"), date.minusDays(1), 999L)).isTrue();
        assertThat(cursor.precedes(new BigDecimal("300"), date, 49L)).isTrue();
        assertThat(cursor.precedes(new BigDecimal("300"), date, 50L)).isFalse();
        assertThat(cursor.precedes(new BigDecimal("300"), date.plusDays(1), 1L)).isFalse();
        assertThat(cursor.precedes(new BigDecimal("301"), date.minusDays(9), 1L)).isFalse();
    }
}
