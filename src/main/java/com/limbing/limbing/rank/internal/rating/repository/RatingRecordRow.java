package com.limbing.limbing.rank.internal.rating.repository;

import java.time.LocalDate;

/**
 * [INTERNAL] 레이팅 표본 한 건 — 창 안의 영상 있는 완등 기록.
 *
 * <p>통합 난이도는 담기지 않는다 — gym 모듈 소유라 서비스가 public API 로 환산한다
 * ({@code StatisticsRecordRow} 와 같은 원칙).
 *
 * <p>{@code public} 인 이유는 QueryDSL {@code Projections.constructor} 가 리플렉션으로
 * <b>public 생성자만</b> 찾기 때문이다. 모듈 밖 노출은 {@code internal} 패키지 규약이 막는다.
 */
public record RatingRecordRow(Long recordId, Long gymId, Long gymDifficultyId, LocalDate climbDate) {
}
