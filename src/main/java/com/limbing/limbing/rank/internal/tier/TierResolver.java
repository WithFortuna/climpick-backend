package com.limbing.limbing.rank.internal.tier;

import java.math.BigDecimal;
import java.util.List;

import com.limbing.limbing.user.Tier;

/**
 * [DOMAIN] 레이팅 → 티어 판정 (HISTORY-008).
 *
 * <p>스프링 빈이 아니라 평범한 객체다. 컷 표를 생성자로 받으므로 판정 규칙을 컨테이너 없이 검증할 수
 * 있고, property 조립은 {@code TierConfig} 의 {@code @Bean} 메서드가 맡는다.
 */
public final class TierResolver {

    /** 하한 포함·상한 미포함 구간의 시작점. {@code division} 은 단일 디비전 티어에서 null 이다. */
    public record TierCut(Tier tier, Integer division, BigDecimal floor) {
    }

    private final List<TierCut> cuts;

    /** 하한이 순증하도록 정렬·검증된 표를 받는다. 그 검증은 property 바인딩 시점에 끝난다. */
    public TierResolver(List<TierCut> cuts) {
        if (cuts == null || cuts.isEmpty()) {
            throw new IllegalArgumentException("tier cuts must not be empty");
        }
        this.cuts = List.copyOf(cuts);
    }

    /**
     * 레이팅이 아직 산출되지 않았으면 null(언랭크)이다. 이 조건은 {@code UserRatingResponse.from}
     * 이 {@code available = false} 를 내는 조건과 반드시 같아야 한다 — 어긋나면 레이팅은 없는데
     * 티어만 붙은 응답이 나간다.
     *
     * <p>비교는 {@code compareTo} 로 한다. {@code rating_score} 가 {@code DECIMAL(10,1)} 이라
     * {@code doubleValue()} 로 접으면 경계값(199.9)이 반대편으로 넘어갈 수 있다.
     */
    public TierRank resolve(BigDecimal ratingScore, int ratingSampleCount) {
        if (ratingSampleCount < 1 || ratingScore == null) {
            return null;
        }
        int index = indexOf(ratingScore);
        TierCut current = cuts.get(index);
        if (index == cuts.size() - 1) {
            return new TierRank(current.tier(), current.division(), current.floor(), null, null);
        }
        BigDecimal nextFloor = cuts.get(index + 1).floor();
        return new TierRank(current.tier(), current.division(), current.floor(),
                nextFloor, nextFloor.subtract(ratingScore));
    }

    /**
     * 디비전을 무시한 티어 구간 {@code [floor, nextTierFloor)} (RANK-003 같은 랭크대).
     *
     * <p>가장 낮은 티어의 {@code floor} 는 null(열림)이다 — {@link #resolve} 가 첫 하한보다 낮은 값도 첫 티어로
     * 판정하므로 구간도 같게 열어야 두 판정이 어긋나지 않는다. 가장 높은 티어의 {@code nextTierFloor} 도 null 이다.
     */
    public TierBand tierBandOf(BigDecimal ratingScore) {
        Tier tier = cuts.get(indexOf(ratingScore)).tier();
        int first = -1;
        int next = -1;
        for (int i = 0; i < cuts.size(); i++) {
            if (cuts.get(i).tier() == tier) {
                if (first < 0) {
                    first = i;
                }
            } else if (first >= 0) {
                next = i;
                break;
            }
        }
        BigDecimal floor = first == 0 ? null : cuts.get(first).floor();
        BigDecimal nextTierFloor = next < 0 ? null : cuts.get(next).floor();
        return new TierBand(tier, floor, nextTierFloor);
    }

    private int indexOf(BigDecimal ratingScore) {
        for (int i = cuts.size() - 1; i >= 0; i--) {
            if (ratingScore.compareTo(cuts.get(i).floor()) >= 0) {
                return i;
            }
        }
        return 0;
    }
}
