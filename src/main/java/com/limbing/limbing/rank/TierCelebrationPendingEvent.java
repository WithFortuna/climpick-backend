package com.limbing.limbing.rank;

import com.limbing.limbing.user.Tier;

/**
 * 사용자 행동으로 레이팅이 평가된 결과 승급 연출이 새로 pending 이 됐다 (RANK-009). 발행은 rank, 수신은 notification 이다.
 *
 * <p>rank 가 성취 스냅샷을 갱신한 트랜잭션 안에서 발행한다. 관리자 정정·배치 경로의 승급은 발행하지 않는다 — 그 사용자는
 * 다음 앱 진입 조회에서 연출을 본다.
 *
 * @param tier 새로 pending 이 된 현재 티어. 수신 측은 payload 에 싣지 않고 로그에만 쓴다
 */
public record TierCelebrationPendingEvent(Long userId, Tier tier) {
}
