package com.limbing.limbing.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URL;
import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import software.amazon.awssdk.core.client.config.SdkClientConfiguration;
import software.amazon.awssdk.core.client.config.SdkClientOption;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@DisplayName("S3 클라이언트 설정")
class S3ConfigTest {

    private static final String BUCKET = "example-media";

    private S3Config s3Config(String region, String endpoint) {
        S3Config config = new S3Config();
        ReflectionTestUtils.setField(config, "accessKey", "test-access-key");
        ReflectionTestUtils.setField(config, "secretKey", "test-secret-key");
        ReflectionTestUtils.setField(config, "region", region);
        ReflectionTestUtils.setField(config, "endpoint", endpoint);
        return config;
    }

    private URL presignPut(S3Presigner presigner) {
        return presigner.presignPutObject(PutObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofMinutes(10))
                        .putObjectRequest(PutObjectRequest.builder().bucket(BUCKET).key("prod/records/a.mp4").build())
                        .build())
                .url();
    }

    @Test
    @DisplayName("엔드포인트 미설정이면 AWS S3 도메인으로 presigned URL을 만든다")
    void shouldPresignAgainstAwsS3_whenEndpointNotConfigured() {
        // given
        S3Config config = s3Config("ap-northeast-2", "");

        // when
        URL url;
        try (S3Presigner presigner = config.s3Presigner()) {
            url = presignPut(presigner);
        }

        // then
        assertThat(url.getHost()).isEqualTo(BUCKET + ".s3.ap-northeast-2.amazonaws.com");
    }

    @Test
    @DisplayName("엔드포인트가 설정되면 해당 엔드포인트로 presigned URL을 만든다")
    void shouldPresignAgainstConfiguredEndpoint_whenEndpointConfigured() {
        // given
        S3Config config = s3Config("auto", "https://account-id.r2.cloudflarestorage.com");

        // when
        URL url;
        try (S3Presigner presigner = config.s3Presigner()) {
            url = presignPut(presigner);
        }

        // then
        assertThat(url.getHost()).endsWith("account-id.r2.cloudflarestorage.com");
        assertThat(url.toString()).contains("prod/records/a.mp4");
    }

    @Test
    @DisplayName("엔드포인트 미설정이면 S3 클라이언트에 엔드포인트를 덮어쓰지 않는다")
    void shouldNotOverrideClientEndpoint_whenEndpointNotConfigured() {
        // given
        S3Config config = s3Config("ap-northeast-2", "");

        // when // then
        try (var client = config.s3Client()) {
            assertThat(client.serviceClientConfiguration().endpointOverride()).isEmpty();
        }
    }

    @Test
    @DisplayName("엔드포인트가 설정되면 S3 클라이언트도 해당 엔드포인트를 쓴다")
    void shouldOverrideClientEndpoint_whenEndpointConfigured() {
        // given
        S3Config config = s3Config("auto", "https://account-id.r2.cloudflarestorage.com");

        // when // then
        try (var client = config.s3Client()) {
            assertThat(client.serviceClientConfiguration().endpointOverride())
                    .hasValueSatisfying(uri -> assertThat(uri.getHost()).isEqualTo("account-id.r2.cloudflarestorage.com"));
        }
    }

    @Test
    @DisplayName("엔드포인트가 설정되면 S3 클라이언트의 chunked encoding을 끈다")
    void shouldDisableChunkedEncoding_whenEndpointConfigured() {
        // given
        S3Config config = s3Config("auto", "https://account-id.r2.cloudflarestorage.com");

        // when // then
        try (S3Client client = config.s3Client()) {
            assertThat(serviceConfiguration(client).chunkedEncodingEnabled()).isFalse();
        }
    }

    @Test
    @DisplayName("엔드포인트 미설정이면 S3 클라이언트의 chunked encoding 기본값을 유지한다")
    void shouldKeepChunkedEncodingDefault_whenEndpointNotConfigured() {
        // given
        S3Config config = s3Config("ap-northeast-2", "");

        // when // then
        try (S3Client client = config.s3Client()) {
            assertThat(serviceConfiguration(client).chunkedEncodingEnabled()).isTrue();
        }
    }

    // S3Configuration 은 공개 API 로 꺼낼 수 없어 내부 클라이언트 설정에서 읽는다.
    private S3Configuration serviceConfiguration(S3Client client) {
        SdkClientConfiguration clientConfiguration =
                (SdkClientConfiguration) ReflectionTestUtils.getField(client, "clientConfiguration");
        return (S3Configuration) clientConfiguration.option(SdkClientOption.SERVICE_CONFIGURATION);
    }
}
