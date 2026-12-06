/**
 * 파이프라인 단계의 ffmpeg 기반 구현. 모듈 밖(앱·워커)에서 직접 쓰지 않는다 — {@link com.limbing.video.core.VideoPostProcessingPipeline} 을 거친다.
 *
 * <ul>
 *   <li>{@link com.limbing.video.core.ffmpeg.VideoValidator} — 2단계. 파일 크기(1KB~500MB)·디코딩 가능 여부(영상 트랙, 길이 > 0)</li>
 *   <li>{@link com.limbing.video.core.ffmpeg.VideoTranscoder} — 3단계. 서빙 기준(긴 변 1920px·30fps·H.264·mp4·10Mbps)을 벗어나면 트랜스코딩, 아니면 원본 그대로</li>
 *   <li>{@link com.limbing.video.core.ffmpeg.ThumbnailExtractor} — 4단계. 서빙본에서 썸네일 JPEG</li>
 *   <li>{@link com.limbing.video.core.ffmpeg.FfmpegRunner} — ffmpeg 프로세스 실행(타임아웃·종료 코드·메트릭). 위 둘이 쓴다</li>
 * </ul>
 *
 * <p>ffmpeg 바이너리는 JAVE 번들(jave-nativebin-*)이 실행 시 아키텍처에 맞게 풀어 준다. 어떤 번들을 싣는지는 가져다 쓰는 모듈이 정한다.
 * 실패는 {@link com.limbing.video.core.failure.VideoProcessingException}(영구 실패)으로 올린다.
 */
package com.limbing.video.core.ffmpeg;
