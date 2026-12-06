/**
 * 영상 후처리 공통 모듈(:video-core)의 진입점. 앱(local 모드)과 Oracle 워커(remote 모드)가 같은 코드로 1~5단계를 돈다.
 *
 * <p>가져다 쓰는 쪽이 아는 것은 이 패키지의 세 타입과 {@link com.limbing.video.core.storage.VideoObjectStorage} 구현뿐이다.
 * <ul>
 *   <li>{@link com.limbing.video.core.VideoCoreConfiguration} — {@code @Import} 해서 빈을 등록한다(앱 컴포넌트 스캔 밖)</li>
 *   <li>{@link com.limbing.video.core.VideoPostProcessingPipeline} — 다운로드 → 검증 → 트랜스코딩 → 썸네일 → 업로드</li>
 *   <li>{@link com.limbing.video.core.ProcessedVideo} — 결과 키. 6단계(URL·COMPLETED·purge 예약)는 앱이 이걸로 한다</li>
 * </ul>
 *
 * <p>하위 패키지
 * <ul>
 *   <li>{@code ffmpeg} — 파이프라인 단계 구현(검증·트랜스코딩·썸네일)과 ffmpeg 프로세스 실행. 모듈 밖에서 쓰지 않는다</li>
 *   <li>{@code storage} — 객체 스토리지 포트와 산출물 키 규칙. 포트 구현(어댑터)은 앱·워커가 각자 둔다</li>
 *   <li>{@code failure} — 영구 실패 예외와 공통 재시도 분류. 앱·워커가 자기 일시 장애(DB·AMQP)를 더해 쓴다</li>
 *   <li>{@code messaging} — 앱 ↔ 워커 메시지 계약(처리 요청·완료)과 큐 이름</li>
 * </ul>
 *
 * <p>의존 방향: 진입점 → {@code ffmpeg}·{@code storage}·{@code failure}. 하위 패키지끼리는 {@code ffmpeg → failure} 만 있다.
 * DB·JPA·Modulith 에 의존하지 않는다.
 */
package com.limbing.video.core;
