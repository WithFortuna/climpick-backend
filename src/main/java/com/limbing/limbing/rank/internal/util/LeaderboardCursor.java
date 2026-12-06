package com.limbing.limbing.rank.internal.util;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

/**
 * [INTERNAL] 리더보드(RANK-003) 목록 커서. 정렬 {@code rating_score DESC, user_id ASC} 의 마지막 행 위치를 인코딩한다.
 * 점수는 {@code toPlainString} 으로 적는다 — {@code toString} 은 지수 표기({@code 1E+3})를 낼 수 있다.
 * 해석할 수 없는 커서는 첫 페이지로 취급한다(user 모듈의 {@code FollowCursor} 와 같다).
 */
public record LeaderboardCursor(BigDecimal lastScore, Long lastUserId) {

    private static final String SEPARATOR = ":";

    public static LeaderboardCursor first() {
        return new LeaderboardCursor(null, null);
    }

    public static String encode(BigDecimal lastScore, long lastUserId) {
        String raw = lastScore.toPlainString() + SEPARATOR + lastUserId;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static Optional<LeaderboardCursor> decode(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return Optional.empty();
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
            String[] parts = raw.split(SEPARATOR, -1);
            if (parts.length != 2) {
                return Optional.empty();
            }
            return Optional.of(new LeaderboardCursor(new BigDecimal(parts[0]), Long.parseLong(parts[1])));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    public boolean isFirst() {
        return lastScore == null || lastUserId == null;
    }
}
