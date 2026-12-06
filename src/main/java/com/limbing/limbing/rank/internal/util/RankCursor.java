package com.limbing.limbing.rank.internal.util;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

/**
 * [INTERNAL] 랭킹 목록 키셋 커서. 정렬 {@code score DESC, userId ASC} 의 마지막 행 위치를 인코딩한다.
 *
 * <p>점수는 {@code toPlainString} 으로 적는다 — {@code toString} 은 지수 표기({@code 1E+3})를 낼 수 있다.
 * 해석할 수 없는 커서는 첫 페이지로 취급한다({@code FollowCursor} 와 같다).
 */
public record RankCursor(BigDecimal lastScore, Long lastUserId) {

    private static final String SEPARATOR = ":";

    public static RankCursor first() {
        return new RankCursor(null, null);
    }

    public static String encode(BigDecimal lastScore, long lastUserId) {
        return CursorCodec.encode(lastScore.toPlainString() + SEPARATOR + lastUserId);
    }

    public static Optional<RankCursor> decode(String encoded) {
        return CursorCodec.decode(encoded).flatMap(raw -> {
            try {
                String[] parts = raw.split(SEPARATOR, -1);
                if (parts.length != 2) {
                    return Optional.empty();
                }
                return Optional.of(new RankCursor(new BigDecimal(parts[0]), Long.parseLong(parts[1])));
            } catch (RuntimeException exception) {
                return Optional.empty();
            }
        });
    }

    public boolean isFirst() {
        return lastScore == null;
    }

    /** 이 행이 커서 위치보다 뒤(다음 페이지 쪽)에 오는지. 첫 페이지 커서면 모든 행이 해당한다. */
    public boolean precedes(BigDecimal score, Long userId) {
        if (isFirst()) {
            return true;
        }
        int byScore = score.compareTo(lastScore);
        return byScore < 0 || (byScore == 0 && userId > lastUserId);
    }

    /** Base64-URL(패딩 없음) 인코딩. 랭크 보드의 모든 커서가 같은 표현을 쓴다. */
    public static final class CursorCodec {

        private CursorCodec() {
        }

        public static String encode(String raw) {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        }

        public static Optional<String> decode(String encoded) {
            if (encoded == null || encoded.isBlank()) {
                return Optional.empty();
            }
            try {
                return Optional.of(new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8));
            } catch (IllegalArgumentException exception) {
                return Optional.empty();
            }
        }
    }
}
