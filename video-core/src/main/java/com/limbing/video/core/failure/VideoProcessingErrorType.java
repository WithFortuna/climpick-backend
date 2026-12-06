package com.limbing.video.core.failure;

/**
 * [video-core] 영상 후처리 실패 유형. 둘 다 영구 실패라 재시도하지 않는다.
 *
 * <p>앱의 {@code ErrorType} 과 같은 code·message 형태지만 HTTP 상태는 두지 않는다 — 후처리는 비동기 큐에서 돌아
 * HTTP 응답으로 나가지 않고, core 는 spring-web 에 의존하지 않는다.
 */
public enum VideoProcessingErrorType {

    /** 디코딩할 수 없거나 크기·길이가 허용 범위를 벗어난 영상. */
    INVALID_VIDEO(
            "RECORD_INVALID_VIDEO",
            "Uploaded file is not a valid video"
    ),
    /** ffmpeg 실패·타임아웃·산출물 누락. */
    PROCESSING_FAILED(
            "RECORD_PROCESSING_FAILED",
            "Failed to process the uploaded video"
    ),
    ;

    private final String code;
    private final String message;

    VideoProcessingErrorType(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String code() {
        return code;
    }

    public String message() {
        return message;
    }
}
