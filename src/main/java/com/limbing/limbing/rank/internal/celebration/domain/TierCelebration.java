package com.limbing.limbing.rank.internal.celebration.domain;

import com.limbing.limbing.user.Tier;

/**
 * [DOMAIN] 티어 승급 연출의 판정 규칙 (RANK-009). "축하한 티어"(celebratedTier) 하나로 pending 을 판단한다.
 *
 * <p>티어의 순서는 {@link Tier} 의 선언 순서다. 언랭크(null)는 어느 티어보다 낮다.
 */
public final class TierCelebration {

    /** 연출 파일이 없는 첫 티어. 첫 배치는 축하하지 않는다. */
    private static final Tier LOWEST_TIER = Tier.BRONZE;

    private TierCelebration() {
    }

    /** 현재 티어가 있고, 브론즈가 아니고, 축하한 티어보다 높을 때만 연출이 남아 있다. */
    public static boolean isPending(Tier currentTier, Tier celebratedTier) {
        return currentTier != null && currentTier != LOWEST_TIER && isHigher(currentTier, celebratedTier);
    }

    /**
     * 레이팅 평가 뒤의 자동 갱신. 축하한 티어를 현재 티어로 상한하되, 브론즈 첫 배치만 예외로 브론즈를 채운다 —
     * 연출이 없는 티어라 클라이언트가 seen 을 보낼 기회가 없다.
     */
    public static Tier adjustedByCurrentTier(Tier currentTier, Tier celebratedTier) {
        if (currentTier == LOWEST_TIER && celebratedTier == null) {
            return LOWEST_TIER;
        }
        return cappedToCurrent(currentTier, celebratedTier);
    }

    /**
     * 축하한 티어가 현재 티어를 넘지 못하게 깎는다. 언랭크(null)는 어느 티어보다 낮다. 올라간 경우는 건드리지 않는다 —
     * 그건 연출을 본 뒤 클라이언트가 seen 으로 올린다.
     *
     * <ul>
     *   <li>언랭크로 돌아가면 null 로 내린다. 다시 배치될 때 브론즈면 브론즈로, 그 위면 pending 이 된다.</li>
     *   <li>강등은 현재 티어로 내린다. 그래야 같은 티어로 다시 올랐을 때 다시 축하한다.</li>
     * </ul>
     */
    private static Tier cappedToCurrent(Tier currentTier, Tier celebratedTier) {
        if (currentTier == null || celebratedTier == null) {
            return null;
        }
        return isHigher(celebratedTier, currentTier) ? currentTier : celebratedTier;
    }

    /**
     * 연출을 본 뒤의 갱신. 받은 티어가 저장값보다 높을 때만 덮어쓴다 — 조회와 재생 사이에 또 올랐을 때 그 위
     * 티어를 덮지 않기 위해서다. 같거나 낮으면 그대로라 두 번 불려도 결과가 같다.
     */
    public static Tier seen(Tier seenTier, Tier celebratedTier) {
        return isHigher(seenTier, celebratedTier) ? seenTier : celebratedTier;
    }

    private static boolean isHigher(Tier tier, Tier than) {
        return than == null || tier.ordinal() > than.ordinal();
    }
}
