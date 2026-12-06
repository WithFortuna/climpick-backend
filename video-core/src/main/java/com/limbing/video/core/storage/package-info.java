/**
 * 객체 스토리지(S3 호환, 운영·테스트는 R2) 쪽 계약.
 *
 * <ul>
 *   <li>{@link com.limbing.video.core.storage.VideoObjectStorage} — 파이프라인이 쓰는 포트. 앱은 {@code S3FileStorage},
 *       워커는 {@code S3VideoObjectStorage} 가 구현한다</li>
 *   <li>{@link com.limbing.video.core.storage.RecordVideoArtifactKeys} — 원본 키에서 썸네일·트랜스코딩본 키를 만드는 규칙.
 *       앱의 실패·삭제 경로도 같은 규칙으로 산출물을 지목하므로 앱과 워커가 같은 key-prefix 를 써야 한다</li>
 * </ul>
 */
package com.limbing.video.core.storage;
