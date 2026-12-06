package com.limbing.video.core.failure;

/**
 * [video-core] 영상 후처리 단계(검증·트랜스코딩·썸네일)의 실패.
 *
 * <p>{@link VideoProcessingErrorType} 모두 <b>영구 실패</b>다 — 같은 입력으로 다시 돌려도 결과가 같으므로 재시도하지 않고
 * DLQ 로 격리한다({@link VideoFailureClassification} 이 재시도 대상으로 보지 않는다). 임시 파일·네트워크 IO 실패는 이 예외가
 * 아니라 {@link java.io.UncheckedIOException} 으로 올라가 재시도된다.
 */
public class VideoProcessingException extends RuntimeException {

    private final VideoProcessingErrorType errorType;

    public VideoProcessingException(VideoProcessingErrorType errorType) {
        super(errorType.message());
        this.errorType = errorType;
    }

    public VideoProcessingException(VideoProcessingErrorType errorType, Throwable cause) {
        super(errorType.message(), cause);
        this.errorType = errorType;
    }

    public VideoProcessingErrorType errorType() {
        return errorType;
    }
}
