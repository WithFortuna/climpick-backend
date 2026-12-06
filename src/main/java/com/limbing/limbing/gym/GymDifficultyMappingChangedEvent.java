package com.limbing.limbing.gym;

/**
 * 관리자가 짐 난이도의 표준 난이도 맵핑을 바꿨다는 사실 통지. 최초 맵핑과 재맵핑을 모두 포함하며,
 * 검수 대기 항목의 승격(매핑 없음 → 매핑 있음)도 최초 맵핑으로서 여기에 든다.
 *
 * <p>맵핑은 짐 난이도 단위이므로 gymDifficultyId 로 스코프한다. 새 표준 난이도가 무엇인지는 싣지
 * 않는다 — 구독 모듈(Record)은 어차피 창 전체를 다시 계산하므로 어떤 값으로 바뀌었는지가 아니라
 * 바뀌었다는 사실만 필요하다.
 */
public record GymDifficultyMappingChangedEvent(Long gymDifficultyId) {
}
