package com.limbing.limbing.common.web.tracking;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import com.limbing.limbing.common.security.internal.auth.AuthenticatedUser;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 시큐리티 체인 안에서 모든 API 요청을 {@link RequestTrackedEvent} 이벤트로 발행한다.
 */
@Slf4j
@Component
public class RequestTrackingFilter extends OncePerRequestFilter {

    public static final String MDC_REQUEST_ID = "requestId";

    private static final int USER_AGENT_MAX_LENGTH = 255;
    private static final int CLIENT_META_VALUE_MAX_LENGTH = 64;
    private static final Set<String> BODY_METHODS = Set.of(
            HttpMethod.POST.name(), HttpMethod.PUT.name(), HttpMethod.PATCH.name(), HttpMethod.DELETE.name());

    private final RequestTrackingProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final List<PathPattern> includedPatterns;
    private final List<PathPattern> excludedPatterns;
    private final List<PathPattern> bodyExcludedPatterns;

    public RequestTrackingFilter(RequestTrackingProperties properties, ApplicationEventPublisher eventPublisher) {
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        PathPatternParser parser = new PathPatternParser();
        this.includedPatterns = parse(parser, properties.includedPaths());
        this.excludedPatterns = parse(parser, properties.excludedPaths());
        this.bodyExcludedPatterns = parse(parser, properties.bodyExcludedPaths());
    }

    private static List<PathPattern> parse(PathPatternParser parser, List<String> patterns) {
        return patterns.stream().map(parser::parse).toList();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        PathContainer path = applicationPath(request);
        return !matchesAny(includedPatterns, path) || matchesAny(excludedPatterns, path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        Instant occurredAt = Instant.now();
        long startNanos = System.nanoTime();
        MDC.put(MDC_REQUEST_ID, requestId);
        try {
            exposeRequestId(response, requestId);
            BodyCapture capture = prepareBodyCapture(request);
            boolean chainCompleted = false;
            try {
                filterChain.doFilter(capture.request(), response);
                chainCompleted = true;
            } finally {
                // 트래킹 실패가 요청을 실패시키면 안 된다. 여기서 나는 예외는 로그 한 줄로 끝낸다.
                try {
                    int status = chainCompleted ? response.getStatus() : statusAfterEscapedException(response);
                    long durationMs = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
                    eventPublisher.publishEvent(
                            buildEvent(request, capture, requestId, occurredAt, status, durationMs));
                } catch (RuntimeException e) {
                    log.warn("[request-tracking] failed to publish event for request {}", requestId, e);
                }
            }
        } finally {
            MDC.remove(MDC_REQUEST_ID);
        }
    }

    private void exposeRequestId(HttpServletResponse response, String requestId) {
        try {
            response.setHeader(properties.requestIdHeader(), requestId);
        } catch (RuntimeException e) {
            log.warn("[request-tracking] failed to set request id header", e);
        }
    }

    private static int statusAfterEscapedException(HttpServletResponse response) {
        int status = response.getStatus();
        return status >= HttpStatus.BAD_REQUEST.value() ? status : HttpStatus.INTERNAL_SERVER_ERROR.value();
    }

    private BodyCapture prepareBodyCapture(HttpServletRequest request) {
        Optional<BodyCapture> passThrough = passThroughBodyCaptureByCondition(request);
        if (passThrough.isPresent())
            return passThrough.get();
        try {
            return BodyCapture.caching(new OverflowAwareRequestWrapper(request, properties.bodyMaxBytes()));
        } catch (RuntimeException e) {
            log.warn("[request-tracking] failed to wrap request body, tracking without body", e);
            return BodyCapture.passThrough(request, null);
        }
    }

    private Optional<BodyCapture> passThroughBodyCaptureByCondition(HttpServletRequest request) {
        if (!BODY_METHODS.contains(request.getMethod()) || hasNoBody(request)) {
            return Optional.of(BodyCapture.passThrough(request, null));
        }
        if (matchesAny(bodyExcludedPatterns, applicationPath(request))) {
            return Optional.of(BodyCapture.passThrough(request, BodyOmittedReason.EXCLUDED));
        }
        if (!isJson(request.getContentType())) {
            return Optional.of(BodyCapture.passThrough(request, BodyOmittedReason.NOT_JSON));
        }
        if (request.getContentLengthLong() > properties.bodyMaxBytes()) {
            return Optional.of(BodyCapture.passThrough(request, BodyOmittedReason.OVERSIZE));
        }
        return Optional.empty();
    }

    private static boolean hasNoBody(HttpServletRequest request) {
        return request.getContentType() == null && request.getContentLengthLong() <= 0;
    }

    private static boolean isJson(String contentType) {
        if (contentType == null) {
            return false;
        }
        try {
            MediaType mediaType = MediaType.parseMediaType(contentType);
            return MediaType.APPLICATION_JSON.isCompatibleWith(mediaType)
                    || mediaType.getSubtype().endsWith("+json");
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static PathContainer applicationPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        return PathContainer.parsePath(uri);
    }

    private static boolean matchesAny(List<PathPattern> patterns, PathContainer path) {
        return patterns.stream().anyMatch(pattern -> pattern.matches(path));
    }

    private RequestTrackedEvent buildEvent(HttpServletRequest request, BodyCapture capture, String requestId,
            Instant occurredAt, int status, long durationMs) {
        ResolvedBody body = resolveBody(capture);
        Principal principal = Principal.current();
        return new RequestTrackedEvent(
                requestId,
                principal.userId(),
                principal.role(),
                request.getMethod(),
                request.getRequestURI(),
                routePattern(request),
                pathVariables(request),
                request.getQueryString(),
                request.getContentType(),
                body.bytes(),
                body.omittedReason(),
                status,
                durationMs,
                truncated(request.getHeader(HttpHeaders.USER_AGENT), USER_AGENT_MAX_LENGTH),
                clientMeta(request),
                occurredAt
        );
    }

    private static ResolvedBody resolveBody(BodyCapture capture) {
        OverflowAwareRequestWrapper wrapper = capture.wrapper();
        if (wrapper == null) {
            return new ResolvedBody(null, capture.omittedReason());
        }
        if (wrapper.overflowed()) {
            return new ResolvedBody(null, BodyOmittedReason.TRUNCATED);
        }
        byte[] cached = wrapper.getContentAsByteArray();    // Controller가 InputStream을 소비하면 여기서 복제된 사본을 읽을 수 있다.
        if (cached.length == 0) {
            return wrapper.getContentLengthLong() == 0
                    ? ResolvedBody.EMPTY
                    : new ResolvedBody(null, BodyOmittedReason.UNREAD);
        }
        return new ResolvedBody(cached, null);
    }

    // Spring 7 은 BEST_MATCHING_PATTERN_ATTRIBUTE 에 패턴 문자열을 넣지만, 타입이 바뀌어도 깨지지 않게 toString 으로 읽는다.
    private static String routePattern(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern == null ? null : pattern.toString();
    }

    private static Map<String, String> pathVariables(HttpServletRequest request) {
        Object variables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (!(variables instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, String> copy = new LinkedHashMap<>();
        map.forEach((key, value) -> copy.put(String.valueOf(key), String.valueOf(value)));
        return copy;
    }

    private static String truncated(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private Map<String, String> clientMeta(HttpServletRequest request) {
        Map<String, String> meta = new LinkedHashMap<>();
        for (String header : properties.clientMetaHeaders()) {
            String value = request.getHeader(header);
            if (value != null) {
                meta.put(header, truncated(value, CLIENT_META_VALUE_MAX_LENGTH));
            }
        }
        return meta;
    }

    // 캐시가 상한에 "닿은" 것과 "넘은" 것을 구분해야 한다. 정확히 상한 크기인 본문은 온전하다.
    private static class OverflowAwareRequestWrapper extends ContentCachingRequestWrapper {
        private boolean overflowed;

        OverflowAwareRequestWrapper(HttpServletRequest request, int cacheLimit) {
            super(request, cacheLimit);
        }

        @Override
        protected void handleContentOverflow(int contentCacheLimit) {
            overflowed = true;
        }

        boolean overflowed() {
            return overflowed;
        }
    }

    private record BodyCapture(
        HttpServletRequest request,
        OverflowAwareRequestWrapper wrapper,
        BodyOmittedReason omittedReason
    ) {
        static BodyCapture passThrough(HttpServletRequest request, BodyOmittedReason reason) {
            return new BodyCapture(request, null, reason);
        }

        static BodyCapture caching(OverflowAwareRequestWrapper wrapper) {
            return new BodyCapture(wrapper, wrapper, null);
        }
    }

    private record ResolvedBody(byte[] bytes, BodyOmittedReason omittedReason) {
        static final ResolvedBody EMPTY = new ResolvedBody(null, null);
    }

    private record Principal(Long userId, String role) {
        static final Principal ANONYMOUS = new Principal(null, null);

        static Principal current() {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
                return ANONYMOUS;
            }
            return new Principal(user.userId(), user.role() == null ? null : user.role().name());
        }
    }
}
