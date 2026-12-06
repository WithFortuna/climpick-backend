/**
 * 앱 ↔ 워커 메시지 계약. 타입 헤더({@code __TypeId__}) 없는 JSON 으로 오가고, 받는 쪽은 리스너 파라미터 타입으로 읽는다
 * — 그래서 이 패키지의 클래스 이름·위치를 바꿔도 메시지 호환은 깨지지 않는다(필드 이름은 깨진다).
 *
 * <ul>
 *   <li>{@link com.limbing.video.core.messaging.RecordVideoProcessMessage} — 처리 요청(앱 outbox → {@code record.video.process})</li>
 *   <li>{@link com.limbing.video.core.messaging.RecordVideoProcessCompletedMessage} — 처리 완료(워커 → {@code record.video.completed})</li>
 *   <li>{@link com.limbing.video.core.messaging.RecordVideoProcessConstant} — 익스체인지·큐·라우팅 키 이름. 토폴로지 선언은 앱 소유</li>
 * </ul>
 */
package com.limbing.video.core.messaging;
