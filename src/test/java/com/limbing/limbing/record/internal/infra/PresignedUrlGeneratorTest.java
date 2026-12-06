package com.limbing.limbing.record.internal.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * 서명은 로컬 연산이라 실제 S3Presigner 를 쓴다. mock 으로는 URL 에 실제로 서명된 만료 시간을 검증할 수 없다.
 */
@DisplayName("PresignedUrlGenerator 단위 테스트")
class PresignedUrlGeneratorTest {

    private S3Presigner s3Presigner;
    private PresignedUrlGenerator presignedUrlGenerator;

    @BeforeEach
    void setUp() {
        s3Presigner = S3Presigner.builder()
                .region(Region.AP_NORTHEAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test-access-key", "test-secret-key")))
                .build();
        presignedUrlGenerator = new PresignedUrlGenerator(s3Presigner);
        ReflectionTestUtils.setField(presignedUrlGenerator, "bucket", "example-test-bucket");
    }

    @AfterEach
    void tearDown() {
        s3Presigner.close();
    }

    @Test
    @DisplayName("업로드 URL 은 1시간 동안 유효하다")
    void shouldSignUploadUrlForOneHour_whenPresignPut() {
        // when
        PresignedUrlGenerator.PresignedUpload upload =
                presignedUrlGenerator.presignPut("records/video.mp4", "video/mp4");

        // then
        assertThat(upload.expiresInSeconds()).isEqualTo(3600);
        assertThat(signedExpiresOf(upload.url())).isEqualTo("3600");
    }

    @Test
    @DisplayName("공유 재생 URL 은 업로드 연장과 무관하게 10분 동안 유효하다")
    void shouldKeepInlineUrlAtTenMinutes_whenPresignGetInline() {
        // when
        PresignedUrlGenerator.PresignedDownload download =
                presignedUrlGenerator.presignGetInline("records/video.mp4");

        // then
        assertThat(download.expiresInSeconds()).isEqualTo(600);
        assertThat(signedExpiresOf(download.url())).isEqualTo("600");
    }

    private static String signedExpiresOf(String url) {
        return Arrays.stream(URI.create(url).getRawQuery().split("&"))
                .filter(param -> param.startsWith("X-Amz-Expires="))
                .map(param -> param.substring("X-Amz-Expires=".length()))
                .findFirst()
                .orElseThrow();
    }
}
