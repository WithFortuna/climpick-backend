package com.limbing.video.core.messaging;

/**
 * 영상 후처리 완료 메시지(워커 → 앱). URL 이 아니라 <b>객체 키</b>를 보낸다 — 공개 URL 조립은 앱의 {@code MediaUrlResolver} 몫이다.
 *
 * <p>at-least-once 라 같은 기록의 완료가 두 번 올 수 있다. 앱은 기록이 PROCESSING 일 때만 반영한다.
 *
 * @param recordId     대상 기록 ID
 * @param sourceKey    원본 영상 키(처리 요청 메시지의 objectKey)
 * @param servingKey   서빙할 영상 키. 트랜스코딩하지 않았으면 sourceKey 와 같다
 * @param thumbnailKey 썸네일 키
 * @param transcoded   트랜스코딩 여부 — true 면 앱이 원본 purge 를 예약한다
 */
public record RecordVideoProcessCompletedMessage(
        Long recordId,
        String sourceKey,
        String servingKey,
        String thumbnailKey,
        boolean transcoded
) {
}
