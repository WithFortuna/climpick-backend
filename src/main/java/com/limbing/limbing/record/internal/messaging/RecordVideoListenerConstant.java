package com.limbing.limbing.record.internal.messaging;

/**
 * [INTERNAL] 영상 후처리 리스너의 앱 전용 상수 — 리스너 팩토리·리스너 id·처리 모드 설정 키.
 *
 * <p>큐·익스체인지·라우팅 키 이름은 워커와의 계약이라 {@link com.limbing.video.core.messaging.RecordVideoProcessConstant}
 * (:video-core)에 있고, 앱도 그걸 바로 쓴다.
 */
public final class RecordVideoListenerConstant {

    private RecordVideoListenerConstant() {
    }

    public static final String LISTENER_FACTORY = "recordVideoListenerContainerFactory";

    /** 리스너 id. 통합 테스트에서 컨테이너를 정지/관측하기 위해 식별한다. */
    public static final String PROCESS_LISTENER_ID = "recordVideoProcessListener";
    public static final String DLQ_LISTENER_ID = "recordVideoDlqListener";
    public static final String COMPLETED_LISTENER_ID = "recordVideoCompletedListener";
    public static final String COMPLETED_DLQ_LISTENER_ID = "recordVideoCompletedDlqListener";

    /** 처리 모드 설정 키. local(기본): 앱이 처리 큐를 소비, remote: 워커만 소비. */
    public static final String PROCESSING_MODE_PROPERTY = "record.video.processing.mode";
}
