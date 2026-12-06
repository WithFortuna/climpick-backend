package com.limbing.limbing.record;

/**
 * 공개→비공개 전이(삭제·영상 교체)에서만, 발행 측 트랜잭션 안에서 발행된다.
 * 다시 공개돼도 반대 이벤트는 없다.
 *
 * @param recordId 비공개로 전환된 기록
 * @param ownerId  기록 소유자
 */
public record RecordUnpublishedEvent(Long recordId, Long ownerId) {
}
