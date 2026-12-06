package com.limbing.limbing.record.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

import com.limbing.video.core.failure.VideoProcessingErrorType;
import com.limbing.video.core.failure.VideoProcessingException;

import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

@DisplayName("영상 후처리 실패 분류기")
class RecordVideoFailureClassifierTest {

    private final RecordVideoFailureClassifier classifier = new RecordVideoFailureClassifier();

    @Test
    @DisplayName("임시 파일 IO 실패는 재시도한다 (래핑된 cause 체인 포함)")
    void io_실패는_재시도한다() {
        assertThat(classifier.isRetryable(new IOException("disk"))).isTrue();
        assertThat(classifier.isRetryable(new UncheckedIOException(new IOException("disk")))).isTrue();
        assertThat(classifier.isRetryable(new RuntimeException("listener wrapper",
                new UncheckedIOException(new IOException("disk"))))).isTrue();
    }

    @Test
    @DisplayName("S3 클라이언트 측(연결/타임아웃) 실패는 재시도한다")
    void s3_클라이언트_실패는_재시도한다() {
        assertThat(classifier.isRetryable(SdkClientException.create("connection reset"))).isTrue();
    }

    @Test
    @DisplayName("S3 서버 오류는 5xx 만 재시도하고 4xx(NoSuchKey 등)는 재시도하지 않는다")
    void s3_서버오류는_5xx만_재시도한다() {
        S3Exception serverError = (S3Exception) S3Exception.builder()
                .message("internal error").statusCode(500).build();
        NoSuchKeyException noSuchKey = NoSuchKeyException.builder()
                .message("no such key").statusCode(404).build();

        assertThat(classifier.isRetryable(serverError)).isTrue();
        assertThat(classifier.isRetryable(noSuchKey)).isFalse();
    }

    @Test
    @DisplayName("DB 일시 장애(쿼리 타임아웃 등)는 재시도한다")
    void db_일시장애는_재시도한다() {
        assertThat(classifier.isRetryable(new QueryTimeoutException("timeout"))).isTrue();
    }

    @Test
    @DisplayName("영상 결함·ffmpeg 실패(VideoProcessingException)는 재시도하지 않는다")
    void 영상결함은_재시도하지_않는다() {
        assertThat(classifier.isRetryable(
                new VideoProcessingException(VideoProcessingErrorType.INVALID_VIDEO))).isFalse();
        assertThat(classifier.isRetryable(
                new VideoProcessingException(VideoProcessingErrorType.PROCESSING_FAILED))).isFalse();
        assertThat(classifier.isRetryable(new IllegalStateException("unexpected"))).isFalse();
    }
}
