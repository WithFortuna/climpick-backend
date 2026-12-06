package com.limbing.limbing.user;

/**
 * 사용자의 공개 영상 수가 바뀌었음을 알린다 (USER-003 ⑭).
 *
 * <p>현 단계는 모든 영상이 공개라고 전제하므로 "공개"는 후처리까지 끝난(COMPLETED) 미삭제
 * 기록을 뜻한다. 그 조건을 드나드는 전이에서만 발행되며 delta 는 +1 또는 -1 이다.
 *
 * <p>발행자는 record 모듈이지만 타입은 user 모듈이 소유한다 — record 가 이미 user 에
 * 의존하고 있어, 반대 방향으로 타입을 두면 모듈 순환이 생긴다.
 *
 * @param userId 기록 소유자
 * @param delta  공개 영상 수 증감
 */
public record PublicRecordCountChangedEvent(Long userId, int delta) {

    public static PublicRecordCountChangedEvent published(Long userId) {
        return new PublicRecordCountChangedEvent(userId, 1);
    }

    public static PublicRecordCountChangedEvent unpublished(Long userId) {
        return new PublicRecordCountChangedEvent(userId, -1);
    }
}
