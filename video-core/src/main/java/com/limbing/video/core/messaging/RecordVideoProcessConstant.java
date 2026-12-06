package com.limbing.video.core.messaging;

/**
 * 영상 후처리 큐·익스체인지 이름 — 앱과 워커의 계약. 토폴로지 선언은 앱만 한다(워커 계정은 configure 권한이 없다).
 *
 * <p>메시지는 타입 헤더({@code __TypeId__}) 없이 JSON 으로 보낸다. 받는 쪽은 리스너 메서드 파라미터 타입으로 역직렬화한다.
 * 그래서 메시지 클래스의 패키지가 바뀌어도 호환이 깨지지 않는다 — 보내는 쪽도 반드시 헤더 없이 보내야 한다.
 */
public final class RecordVideoProcessConstant {

    private RecordVideoProcessConstant() {
    }

    /** 처리 요청: 앱(outbox) → 앱 처리 리스너(local 모드) 또는 워커(remote 모드). */
    public static final String PROCESS_EXCHANGE = "record.video.process.exchange";
    public static final String PROCESS_ROUTING_KEY = "record.video.process";
    public static final String PROCESS_QUEUE = "record.video.process";

    /** 처리 요청의 dead-letter. 재시도 소진·영구 실패 시 브로커가 옮기고 앱이 FAILED 로 마킹한다. */
    public static final String DLX_EXCHANGE = "record.video.dlx";
    public static final String DLQ_ROUTING_KEY = "record.video.dlq";
    public static final String DLQ_QUEUE = "record.video.dlq";

    /** 처리 완료: 워커 → 앱 완료 리스너. */
    public static final String COMPLETED_EXCHANGE = "record.video.completed.exchange";
    public static final String COMPLETED_ROUTING_KEY = "record.video.completed";
    public static final String COMPLETED_QUEUE = "record.video.completed";

    /** 처리 완료의 dead-letter. 앱이 완료 반영에 끝내 실패한 건 — 로그·메트릭만 남기고 재처리는 수동. */
    public static final String COMPLETED_DLX_EXCHANGE = "record.video.completed.dlx";
    public static final String COMPLETED_DLQ_ROUTING_KEY = "record.video.completed.dlq";
    public static final String COMPLETED_DLQ_QUEUE = "record.video.completed.dlq";
}
