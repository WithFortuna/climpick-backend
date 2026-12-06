package com.limbing.limbing.rank.internal.achievement.event;

/**
 * [INTERNAL] 사용자 행동이 띄운 레이팅 재계산이 반영됐다 (RANK-008 A·B·D). 성취 평가의 입력이다.
 *
 * <p>값을 싣지 않는다 — 평가가 스냅샷을 잠근 뒤 현재값을 직접 읽어야 재발행·순서 뒤바뀜에도 판정이 같다.
 */
public record RatingAppliedEvent(Long userId) {
}
