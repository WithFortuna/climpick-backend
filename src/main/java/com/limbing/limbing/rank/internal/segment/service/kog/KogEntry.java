package com.limbing.limbing.rank.internal.segment.service.kog;

import java.math.BigDecimal;
import java.util.Comparator;

import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;
import com.limbing.limbing.rank.internal.segment.service.common.BoardEntry;
import com.limbing.limbing.rank.internal.segment.service.kog.KogStandings.KogStanding;

/**
 * [INTERNAL] 한 사용자의 KOG 누적. 사용자 × 난이도 행을 {@link #add} 로 하나씩 쌓은 뒤 {@link #rate} 로 레이팅을
 * 매긴다.
 *
 * <p>1항은 상위 200 절단 없이 창 안 표본 전부의 합이다(10.1 ①). 완등 수는 표본이 아닌 완등(미매핑·난이도
 * 미입력)도 센다 — 행의 "완등 n개" 는 이 암장에서 올린 완등 전체다.
 */
final class KogEntry implements BoardEntry<KogStanding> {

    private static final Comparator<StandardDifficultyInfo> HIGHER_FIRST =
            Comparator.comparingInt(StandardDifficultyInfo::scoreValue).reversed()
                    .thenComparing(StandardDifficultyInfo::standardDifficultyId, Comparator.reverseOrder());

    private final Long userId;
    private long scoreSum;
    private int sampleCount;
    private long completedCount;
    private StandardDifficultyInfo highest;
    private BigDecimal rating;

    KogEntry(Long userId) {
        this.userId = userId;
    }

    /** @param standard 통합 난이도에 매핑되지 않았거나 난이도 미입력이면 null — 완등 수에만 든다 */
    void add(StandardDifficultyInfo standard, long count) {
        completedCount += count;
        if (standard == null) {
            return;
        }
        scoreSum += (long) standard.scoreValue() * count;
        sampleCount += Math.toIntExact(count);
        if (highest == null || HIGHER_FIRST.compare(standard, highest) < 0) {
            highest = standard;
        }
    }

    boolean hasSample() {
        return sampleCount > 0;
    }

    /** 표본이 있을 때만 부른다. 표본이 없으면 레이팅이 정의되지 않는다. */
    KogEntry rate() {
        rating = RatingFormula.calculate(scoreSum, sampleCount);
        return this;
    }

    @Override
    public Long userId() {
        return userId;
    }

    /** 레이팅. {@link #rate} 전에는 null 이다. */
    @Override
    public BigDecimal score() {
        return rating;
    }

    @Override
    public KogStanding toStanding(long rank) {
        return new KogStanding(rank, userId, rating, sampleCount, completedCount,
                highest.standardDifficultyId(), highest.name());
    }
}
