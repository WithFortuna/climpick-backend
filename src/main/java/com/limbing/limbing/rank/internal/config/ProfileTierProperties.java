package com.limbing.limbing.rank.internal.config;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.user.Tier;

/**
 * 프로필 티어 컷 (HISTORY-008 D3).
 *
 * <p>어긋난 컷 표는 조용히 잘못된 티어를 내리는 대신 기동을 실패시킨다. 티어는 사용자에게
 * 보이는 등급이라, 하한이 역전된 표로 몇 시간 서비스하는 것이 배포 실패보다 나쁘다.
 */
@ConfigurationProperties(prefix = "limbing.profile.tier")
public record ProfileTierProperties(List<TierCutProperty> cuts) {

    /** 한 티어의 디비전 하한 목록. 낮은 디비전(III)부터 오름차순으로 적는다. */
    public record TierCutProperty(Tier tier, List<BigDecimal> divisions) {
    }

    private static final int DIVISIONS_PER_TIER = 3;

    /** 디비전이 하나뿐인 티어. 그 위가 없어 "다음 디비전까지" 를 계산할 수 없다. */
    private static final Tier SINGLE_DIVISION_TIER = Tier.MASTER;

    public ProfileTierProperties {
        requireEveryTier(cuts);
        requireDivisionCounts(cuts);
        requireAscendingFloors(cuts);
        cuts = List.copyOf(cuts);
    }

    public List<TierResolver.TierCut> toCuts() {
        List<TierResolver.TierCut> flattened = new ArrayList<>();
        for (TierCutProperty cut : cuts) {
            int size = cut.divisions().size();
            for (int i = 0; i < size; i++) {
                Integer division = size == 1 ? null : size - i;
                flattened.add(new TierResolver.TierCut(cut.tier(), division, cut.divisions().get(i)));
            }
        }
        return List.copyOf(flattened);
    }

    private static void requireEveryTier(List<TierCutProperty> cuts) {
        if (cuts == null || cuts.isEmpty()) {
            throw new IllegalArgumentException("limbing.profile.tier.cuts must be configured");
        }
        Set<Tier> declared = EnumSet.noneOf(Tier.class);
        for (TierCutProperty cut : cuts) {
            if (cut == null || cut.tier() == null) {
                throw new IllegalArgumentException("limbing.profile.tier.cuts requires a tier for every entry");
            }
            if (!declared.add(cut.tier())) {
                throw new IllegalArgumentException("limbing.profile.tier.cuts declares " + cut.tier() + " twice");
            }
        }
        Set<Tier> missing = EnumSet.allOf(Tier.class);
        missing.removeAll(declared);
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("limbing.profile.tier.cuts is missing tiers: " + missing);
        }
    }

    private static void requireDivisionCounts(List<TierCutProperty> cuts) {
        for (TierCutProperty cut : cuts) {
            int expected = cut.tier() == SINGLE_DIVISION_TIER ? 1 : DIVISIONS_PER_TIER;
            List<BigDecimal> divisions = cut.divisions();
            if (divisions == null || divisions.size() != expected) {
                throw new IllegalArgumentException("limbing.profile.tier.cuts: " + cut.tier()
                        + " must declare exactly " + expected + " division floor(s)");
            }
            if (divisions.contains(null)) {
                throw new IllegalArgumentException("limbing.profile.tier.cuts: " + cut.tier()
                        + " has a null division floor");
            }
        }
    }

    /**
     * 티어 사이와 디비전 사이를 한 줄로 이어 검사한다. 구간이 하한 포함·상한 미포함이라 같은 값이
     * 두 번 나오면 위쪽 구간이 통째로 닿을 수 없는 죽은 구간이 된다.
     */
    private static void requireAscendingFloors(List<TierCutProperty> cuts) {
        BigDecimal previous = null;
        for (TierCutProperty cut : cuts) {
            for (BigDecimal floor : cut.divisions()) {
                if (previous != null && floor.compareTo(previous) <= 0) {
                    throw new IllegalArgumentException("limbing.profile.tier.cuts floors must strictly ascend, but "
                            + cut.tier() + " declares " + floor + " after " + previous);
                }
                previous = floor;
            }
        }
    }
}
