package com.limbing.limbing.common.web.tracking;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * @param includedPaths     트래킹할 경로 패턴 (PathPattern 문법). 여기에 안 걸리면 기록하지 않는다
 * @param excludedPaths     included 에 걸려도 제외할 경로 패턴 (PathPattern 문법)
 * @param bodyExcludedPaths 요청은 기록하되 본문은 수집하지 않을 경로 패턴 (PathPattern 문법)
 * @param bodyMaxBytes      캐시할 JSON 본문 상한. 초과분은 저장하지 않는다
 * @param clientMetaHeaders 있으면 함께 담는 클라이언트 메타 헤더 이름
 * @param requestIdHeader   발급한 요청 ID 를 돌려줄 응답 헤더 이름
 */
@ConfigurationProperties(prefix = "tracking")
public record RequestTrackingProperties(
        List<String> includedPaths,
        List<String> excludedPaths,
        List<String> bodyExcludedPaths,
        int bodyMaxBytes,
        List<String> clientMetaHeaders,
        String requestIdHeader
) {
    public RequestTrackingProperties {
        if (bodyMaxBytes <= 0) {
            throw new IllegalArgumentException("tracking.body-max-bytes must be positive: " + bodyMaxBytes);
        }
        if (!StringUtils.hasText(requestIdHeader)) {
            throw new IllegalArgumentException("tracking.request-id-header must not be blank");
        }
        includedPaths = includedPaths == null ? List.of() : List.copyOf(includedPaths);
        excludedPaths = excludedPaths == null ? List.of() : List.copyOf(excludedPaths);
        bodyExcludedPaths = bodyExcludedPaths == null ? List.of() : List.copyOf(bodyExcludedPaths);
        clientMetaHeaders = clientMetaHeaders == null ? List.of() : List.copyOf(clientMetaHeaders);
    }
}
