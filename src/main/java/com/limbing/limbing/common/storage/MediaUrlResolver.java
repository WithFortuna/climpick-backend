package com.limbing.limbing.common.storage;

import java.util.List;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * [SHARED] 미디어 공개 URL 조립·역파싱의 단일 창구.
 *
 * <p>{@code public-base-url} 미설정 시 S3 virtual-hosted–style 도메인으로 fallback 하므로
 * 설정 없는 환경에서는 기존 하드코딩 URL 과 동일한 결과를 낸다. DB 에는 CDN 전환 이전에
 * 저장된 S3 도메인 URL 이 남아 있으므로, 역파싱은 설정 base URL 과 레거시 S3 도메인
 * 양쪽 prefix 를 모두 인식한다.
 */
@Component
public class MediaUrlResolver {

    /**
     * R2 이전 전 S3 버킷의 도메인. 활성 버킷 설정과 무관하게 고정한다 — 버킷을 바꿔도 DB 에 남은
     * 이 도메인 URL(records.video_url 등)을 키로 되돌려야 영상 삭제 예약·회원 파기가 올바른 객체를 가리킨다.
     */
    private static final String PREVIOUS_S3_BUCKET_PREFIX =
            "https://example-legacy-bucket.s3.ap-northeast-2.amazonaws.com/";

    private final String publicBasePrefix;
    private final List<String> knownUrlPrefixes;

    public MediaUrlResolver(
            @Value("${cloud.aws.s3.public-base-url:}") String publicBaseUrl,
            @Value("${cloud.aws.s3.bucket}") String bucket,
            @Value("${cloud.aws.region.static}") String region,
            @Value("${cloud.aws.s3.endpoint:}") String endpoint) {
        boolean publicBaseUrlMissing = publicBaseUrl == null || publicBaseUrl.isBlank();
        // S3 도메인 fallback 은 AWS S3 에서만 실재한다. R2 등 엔드포인트를 쓰는데 base-url 이 없으면
        // 존재하지 않는 도메인 URL 이 DB 에 쌓이므로 기동 단계에서 막는다.
        if (publicBaseUrlMissing && endpoint != null && !endpoint.isBlank()) {
            throw new IllegalStateException(
                    "cloud.aws.s3.endpoint 를 쓰려면 cloud.aws.s3.public-base-url(MEDIA_PUBLIC_BASE_URL)이 필요하다");
        }
        String legacyS3Prefix = "https://" + bucket + ".s3." + region + ".amazonaws.com/";
        this.publicBasePrefix = publicBaseUrlMissing
                ? legacyS3Prefix
                : stripTrailingSlash(publicBaseUrl) + "/";
        this.knownUrlPrefixes = Stream.of(publicBasePrefix, legacyS3Prefix, PREVIOUS_S3_BUCKET_PREFIX)
                .distinct()
                .toList();
    }

    public String toPublicUrl(String objectKey) {
        return publicBasePrefix + objectKey;
    }

    /**
     * 저장된 값이 알려진 공개 URL 이면 객체 키로 되돌리고, 이미 객체 키면 그대로 반환한다.
     * (레코드는 PENDING 단계에서는 객체 키를, COMPLETED 이후에는 공개 URL 을 보관하므로 양쪽을 모두 수용한다.)
     */
    public String toObjectKey(String urlOrKey) {
        if (urlOrKey == null) {
            return null;
        }
        return knownUrlPrefixes.stream()
                .filter(urlOrKey::startsWith)
                .findFirst()
                .map(prefix -> urlOrKey.substring(prefix.length()))
                .orElse(urlOrKey);
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
