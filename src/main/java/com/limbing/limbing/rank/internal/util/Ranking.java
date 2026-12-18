package com.limbing.limbing.rank.internal.util;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import org.jspecify.annotations.NonNull;

/**
 * [INTERNAL] 랭크 보드 공통 순위 부여 (10.1 ②③).
 *
 * <p>SQL {@code RANK()} 와 같다 — 점수가 같으면 같은 순위, 다음 순위는 동순위 인원만큼 건너뛴다(1·2·2·4).
 * 동순위 안의 나열 순서는 {@code user_id ASC} 로 고정한다. 이 순서는 우열이 아니다.
 *
 * <p>점수 비교는 {@code compareTo} 다. {@code equals} 는 scale 까지 보므로 {@code 90.0} 과 {@code 90.00} 을
 * 다른 점수로 친다.
 */
public final class Ranking {

    public record Entry(Long userId, BigDecimal score) {
    }

    public record Ranked<T>(long rank, T item) {
    }

    private Ranking() {
    }

    public static List<Ranked<Entry>> rank(List<Entry> entries) {
        return rank(entries, Entry::userId, Entry::score);
    }

    /**
     * 점수 내림차순으로 순위를 붙인다. 보드마다 행에 싣는 값이 달라(완등 수·방문 일수 등) 행 타입을 그대로 받는다.
     *
     * <p>순위 규칙은 SQL {@code RANK()} 다 — 같은 점수는 같은 순위, 다음 순위는 동순위 인원만큼 건너뛴다.
     * <pre>
     * 점수         100  90  90  80
     * RANK()        1   2   2   4   ← 이 메서드
     * DENSE_RANK()  1   2   2   3
     * ROW_NUMBER()  1   2   3   4
     * </pre>
     * 동순위끼리는 {@code userId} 오름차순으로 나열한다. 나열 순서일 뿐 우열이 아니다.
     */
    public static <T> List<Ranked<T>> rank(List<T> items, Function<T, Long> userIdOf, Function<T, BigDecimal> scoreOf) {
        List<T> sorted = sortItems(items, userIdOf, scoreOf);

        List<Ranked<T>> ranked = new ArrayList<>(sorted.size());
        BigDecimal previousScore = null;
        long currentRank = 0;
        for (int index = 0; index < sorted.size(); index++) {
            T item = sorted.get(index);
            BigDecimal score = scoreOf.apply(item);
            if (previousScore != null && sameScore(score, previousScore)) {
                addWithSameRank(ranked, currentRank, item);
            } else {
                currentRank = index + 1L;
                previousScore = score;
            }
        }
        return ranked;
    }

    private static <T> @NonNull List<T> sortItems(List<T> items, Function<T, Long> userIdOf,
        Function<T, BigDecimal> scoreOf) {
        Comparator<T> order = Comparator.<T, BigDecimal>comparing(scoreOf, Comparator.reverseOrder())
                .thenComparing(userIdOf);
        checkNotNull(items, userIdOf, scoreOf);
        List<T> sorted = items.stream()
            .sorted(order)
            .toList();
        return sorted;
    }

    private static <T> boolean addWithSameRank(List<Ranked<T>> ranked, long currentRank, T item) {
        return ranked.add(new Ranked<>(currentRank, item));
    }

    private static boolean sameScore(BigDecimal score, BigDecimal previousScore) {
        return score.compareTo(previousScore) == 0;
    }

    private static <T> void checkNotNull(List<T> items, Function<T, Long> userIdOf, Function<T, BigDecimal> scoreOf) {
        for (T item : items) {
            Objects.requireNonNull(userIdOf.apply(item), "userId must not be null");
            Objects.requireNonNull(scoreOf.apply(item), "score must not be null");
        }
    }
}
