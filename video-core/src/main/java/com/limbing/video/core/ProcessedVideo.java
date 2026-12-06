package com.limbing.video.core;

/**
 * [video-core] 후처리 1~5단계(다운로드·검증·트랜스코딩·썸네일·업로드)의 결과. 모두 객체 키다.
 *
 * @param sourceKey    원본 영상 키
 * @param servingKey   서빙할 영상 키. 트랜스코딩하지 않았으면 {@code sourceKey} 와 같다
 * @param thumbnailKey 썸네일 키
 * @param transcoded   트랜스코딩했는지 — true 면 원본은 purge 대상이다
 */
public record ProcessedVideo(
        String sourceKey,
        String servingKey,
        String thumbnailKey,
        boolean transcoded
) {
}
