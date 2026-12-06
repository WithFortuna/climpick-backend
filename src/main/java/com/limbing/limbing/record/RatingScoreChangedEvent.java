package com.limbing.limbing.record;

/**
 * 어떤 사용자의 레이팅 표본 점수가 바뀌었다. record(난이도 축 정정)와 rank(표준 난이도 맵핑 변경)가 발행한다.
 *
 * <p>{@link RatingPopulationChangedEvent} 와 구분한다 — 그쪽은 표본 집합(모집단)이 흔들리는
 * 전이(기록 등록·삭제)이고, 여기는 모집단은 그대로인데 표본의 점수 원천(짐 난이도 → 표준
 * 난이도 맵핑)이 바뀐 경우다. 결과는 둘 다 재계산이지만 원인이 다르므로 별도 이벤트로 발행한다.
 *
 * <p>동기 수신 계약과 version 을 싣지 않는 이유는 {@link RatingPopulationChangedEvent} 와 같다.
 *
 * <p>[관리자 출처 전용] 발행자는 관리자 작업(난이도 축 체계 정정, 표준 난이도 맵핑 변경)뿐이다. rank 는 이 이벤트의
 * 재계산을 알림 없이(SILENT) 처리한다 — 랭크 성취 알림(RANK-008)은 사용자 행동에만 나가야 하기 때문이다.
 * 사용자 행동이 레이팅을 바꾸면 이 이벤트가 아니라 {@link RatingPopulationChangedEvent} 를 발행한다. 이 계약을 깨면
 * 사용자의 승급 알림이 조용히 사라진다.
 */
public record RatingScoreChangedEvent(Long userId) {
}
