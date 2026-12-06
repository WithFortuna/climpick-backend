package com.limbing.limbing.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("미디어 공개 URL 조립·역파싱")
class MediaUrlResolverTest {

    private static final String BUCKET = "example-test-bucket";
    private static final String REGION = "ap-northeast-2";
    private static final String S3_BASE = "https://example-test-bucket.s3.ap-northeast-2.amazonaws.com";
    private static final String CDN_BASE = "https://cdn-old.example.com";

    private static final String R2_ENDPOINT = "https://account-id.r2.cloudflarestorage.com";

    private MediaUrlResolver resolverWithoutBaseUrl() {
        return new MediaUrlResolver("", BUCKET, REGION, "");
    }

    private MediaUrlResolver resolverWithBaseUrl(String baseUrl) {
        return new MediaUrlResolver(baseUrl, BUCKET, REGION, "");
    }

    @Test
    @DisplayName("엔드포인트가 설정됐는데 base-url이 없으면 생성 단계에서 실패한다")
    void shouldFailFast_whenEndpointConfiguredWithoutPublicBaseUrl() {
        // when // then
        assertThatThrownBy(() -> new MediaUrlResolver("", "example-media", "auto", R2_ENDPOINT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("public-base-url");
    }

    @Test
    @DisplayName("엔드포인트와 base-url이 함께 설정되면 base-url 도메인으로 공개 URL을 만든다")
    void shouldBuildConfiguredDomainUrl_whenEndpointAndBaseUrlConfigured() {
        // given
        MediaUrlResolver resolver = new MediaUrlResolver("https://cdn.example.com", "example-media", "auto",
                R2_ENDPOINT);

        // when
        String url = resolver.toPublicUrl("prod/records/a.mp4");

        // then
        assertThat(url).isEqualTo("https://cdn.example.com/prod/records/a.mp4");
    }

    @Test
    @DisplayName("base-url 미설정이면 S3 도메인으로 공개 URL을 만든다")
    void shouldBuildS3DomainUrl_whenBaseUrlNotConfigured() {
        // given
        MediaUrlResolver resolver = resolverWithoutBaseUrl();

        // when
        String url = resolver.toPublicUrl("videos/a.mp4");

        // then — 기존 하드코딩 조립(S3FileStorage.toPublicUrl)과 문자열 단위로 동일해야 한다
        assertThat(url).isEqualTo(S3_BASE + "/videos/a.mp4");
    }

    @Test
    @DisplayName("base-url이 설정되면 해당 도메인으로 공개 URL을 만든다")
    void shouldBuildConfiguredDomainUrl_whenBaseUrlConfigured() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE);

        // when
        String url = resolver.toPublicUrl("videos/a.mp4");

        // then
        assertThat(url).isEqualTo(CDN_BASE + "/videos/a.mp4");
    }

    @Test
    @DisplayName("base-url 끝의 슬래시는 정규화되어 이중 슬래시가 생기지 않는다")
    void shouldNormalizeTrailingSlash_whenBaseUrlEndsWithSlash() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE + "/");

        // when
        String url = resolver.toPublicUrl("videos/a.mp4");

        // then
        assertThat(url).isEqualTo(CDN_BASE + "/videos/a.mp4");
    }

    @Test
    @DisplayName("null 입력은 null을 반환한다")
    void shouldReturnNull_whenInputIsNull() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE);

        // when
        String objectKey = resolver.toObjectKey(null);

        // then
        assertThat(objectKey).isNull();
    }

    @Test
    @DisplayName("원시 객체 키는 그대로 반환한다")
    void shouldReturnAsIs_whenInputIsRawObjectKey() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE);

        // when
        String objectKey = resolver.toObjectKey("videos/a.mp4");

        // then
        assertThat(objectKey).isEqualTo("videos/a.mp4");
    }

    @Test
    @DisplayName("base-url이 설정돼 있어도 레거시 S3 도메인 URL에서 키를 복원한다")
    void shouldStripLegacyS3Prefix_whenUrlUsesS3Domain() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE);

        // when
        String objectKey = resolver.toObjectKey(S3_BASE + "/videos/a.mp4");

        // then
        assertThat(objectKey).isEqualTo("videos/a.mp4");
    }

    @Test
    @DisplayName("활성 버킷이 바뀌어도 이전 버킷의 S3 도메인 URL에서 키를 복원한다")
    void shouldStripPreviousBucketS3Prefix_whenActiveBucketChanged() {
        // given
        MediaUrlResolver resolver = new MediaUrlResolver(CDN_BASE, "example-media", "auto", R2_ENDPOINT);

        // when
        String objectKey = resolver.toObjectKey(
                "https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/prod/crews/a.png");

        // then
        assertThat(objectKey).isEqualTo("prod/crews/a.png");
    }

    @Test
    @DisplayName("설정 도메인 URL에서 키를 복원한다")
    void shouldStripConfiguredPrefix_whenUrlUsesConfiguredDomain() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE);

        // when
        String objectKey = resolver.toObjectKey(CDN_BASE + "/videos/a.mp4");

        // then
        assertThat(objectKey).isEqualTo("videos/a.mp4");
    }

    @Test
    @DisplayName("base-url 미설정 시 S3 도메인 URL에서 키를 복원한다")
    void shouldStripS3Prefix_whenBaseUrlNotConfigured() {
        // given
        MediaUrlResolver resolver = resolverWithoutBaseUrl();

        // when
        String objectKey = resolver.toObjectKey(S3_BASE + "/videos/a.mp4");

        // then
        assertThat(objectKey).isEqualTo("videos/a.mp4");
    }

    @Test
    @DisplayName("알 수 없는 도메인 URL은 그대로 반환한다")
    void shouldReturnAsIs_whenUrlUsesUnknownDomain() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE);

        // when
        String objectKey = resolver.toObjectKey("https://other-bucket.s3.ap-northeast-2.amazonaws.com/videos/a.mp4");

        // then
        assertThat(objectKey).isEqualTo("https://other-bucket.s3.ap-northeast-2.amazonaws.com/videos/a.mp4");
    }

    @Test
    @DisplayName("경로 구분자가 포함된 키도 온전히 왕복 변환된다")
    void shouldPreserveSlashesInKey_whenKeyContainsPathSegments() {
        // given
        MediaUrlResolver resolver = resolverWithBaseUrl(CDN_BASE);
        String objectKey = "test/records/2026/08/uuid-1234/thumbnail.jpg";

        // when
        String roundTripped = resolver.toObjectKey(resolver.toPublicUrl(objectKey));

        // then
        assertThat(roundTripped).isEqualTo(objectKey);
    }
}
