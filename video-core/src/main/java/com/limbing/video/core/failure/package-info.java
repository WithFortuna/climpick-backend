/**
 * 후처리 실패의 분류.
 *
 * <ul>
 *   <li>{@link com.limbing.video.core.failure.VideoProcessingException} — 영상 결함·ffmpeg 실패. 유형은
 *       {@link com.limbing.video.core.failure.VideoProcessingErrorType}. 영구 실패라 재시도 없이 DLQ</li>
 *   <li>{@link com.limbing.video.core.failure.VideoFailureClassification} — IO·S3 일시 장애 등 공통 재시도 대상.
 *       앱은 DB 일시 장애를, 워커는 AMQP 일시 장애를 더해 자기 분류기를 만든다</li>
 * </ul>
 */
package com.limbing.video.core.failure;
