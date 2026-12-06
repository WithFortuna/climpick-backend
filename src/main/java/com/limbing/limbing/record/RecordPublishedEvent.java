package com.limbing.limbing.record;

import java.time.LocalDate;

/**
 * 비공개→공개 전이(영상 처리 완료 등)에서만, 발행 측 트랜잭션 안에서 발행된다.
 * {@link RecordUnpublishedEvent} 의 반대 방향이다. 공개를 유지한 채 난이도·날짜를 고치면 발행되지 않는다.
 *
 * @param recordId        공개된 기록
 * @param ownerId         기록 소유자
 * @param gymId           기록한 암장
 * @param gymDifficultyId 암장 난이도. 난이도 미입력이면 null
 * @param climbDate       등반일(기록이 만들어진 지역의 날짜). 없으면 null
 */
public record RecordPublishedEvent(Long recordId, Long ownerId, Long gymId, Long gymDifficultyId,
                                   LocalDate climbDate) {
}
