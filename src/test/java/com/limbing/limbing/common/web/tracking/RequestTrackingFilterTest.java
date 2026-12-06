package com.limbing.limbing.common.web.tracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ContentCachingRequestWrapper;

import com.limbing.limbing.common.security.internal.auth.AuthenticatedUser;
import com.limbing.limbing.common.security.internal.auth.Role;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

@ExtendWith(MockitoExtension.class)
class RequestTrackingFilterTest {

    private static final int BODY_MAX_BYTES = 64;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private RequestTrackingFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RequestTrackingFilter(new RequestTrackingProperties(
                List.of("/api/**"), List.of("/api/internal/**"), List.of("/api/v1/auth/**"),
                BODY_MAX_BYTES, List.of("X-App-Version"), "X-Request-Id"),
                eventPublisher);
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    @DisplayName("GET 요청은 라우트 패턴·경로 변수·쿼리·상태를 담은 이벤트로 발행된다")
    void shouldPublishEventWithRouteAndPathVariables_whenGetHandled() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records/123");
        request.setQueryString("sort=latest");
        FilterChain chain = (req, res) -> {
            req.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/v1/records/{recordId}");
            req.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("recordId", "123"));
            ((HttpServletResponse) res).setStatus(200);
        };
        Instant before = Instant.now();

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        Instant after = Instant.now();
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.method()).isEqualTo("GET");
        assertThat(event.path()).isEqualTo("/api/v1/records/123");
        assertThat(event.routePattern()).isEqualTo("/api/v1/records/{recordId}");
        assertThat(event.pathVariables()).containsEntry("recordId", "123");
        assertThat(event.queryString()).isEqualTo("sort=latest");
        assertThat(event.status()).isEqualTo(200);
        assertThat(event.userId()).isNull();
        assertThat(event.role()).isNull();
        assertThat(event.rawBody()).isNull();
        assertThat(event.bodyOmittedReason()).isNull();
        assertThat(event.requestId()).isNotBlank();
        assertThat(event.occurredAt()).isBetween(before, after);
        assertThat(event.durationMs()).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("허용 목록 밖 경로·제외 경로·OPTIONS 는 이벤트 없이 통과한다")
    void shouldSkipTracking_whenPathNotIncludedOrExcludedOrPreflight() throws Exception {
        // given
        MockHttpServletRequest actuator = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletRequest excluded = new MockHttpServletRequest("GET", "/api/internal/ping");
        MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", "/api/v1/records");
        CountingChain chain = new CountingChain();

        // when
        filter.doFilter(actuator, new MockHttpServletResponse(), chain);
        filter.doFilter(excluded, new MockHttpServletResponse(), chain);
        filter.doFilter(preflight, new MockHttpServletResponse(), chain);

        // then
        assertThat(chain.calls).isEqualTo(3);
        then(eventPublisher).should(never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("컨텍스트 경로가 있어도 애플리케이션 경로 기준으로 허용 목록을 판정한다")
    void shouldMatchAgainstApplicationPath_whenContextPathPresent() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/ctx/api/v1/records");
        request.setContextPath("/ctx");

        // when
        filter.doFilter(request, new MockHttpServletResponse(), new CountingChain());

        // then
        assertThat(publishedEvent().path()).isEqualTo("/ctx/api/v1/records");
    }

    @Test
    @DisplayName("컨트롤러가 읽은 JSON 본문은 그대로 캡처된다")
    void shouldCaptureJsonBody_whenChainReadsBody() throws Exception {
        // given
        byte[] body = "{\"content\":\"hello\"}".getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest request = jsonPost("/api/v1/records", body);

        // when
        filter.doFilter(request, new MockHttpServletResponse(), readingChain());

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.rawBody()).isEqualTo(body);
        assertThat(event.bodyOmittedReason()).isNull();
        assertThat(event.contentType()).startsWith("application/json");
    }

    @Test
    @DisplayName("본문 제외 경로는 래핑하지 않고 EXCLUDED 로 남긴다")
    void shouldOmitBodyAsExcluded_whenPathBodyExcluded() throws Exception {
        // given
        MockHttpServletRequest request = jsonPost("/api/v1/auth/social-login",
                "{\"idToken\":\"secret\"}".getBytes(StandardCharsets.UTF_8));
        AtomicReference<ServletRequest> passed = new AtomicReference<>();

        // when
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> passed.set(req));

        // then
        assertThat(passed.get()).isSameAs(request);
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.rawBody()).isNull();
        assertThat(event.bodyOmittedReason()).isEqualTo(BodyOmittedReason.EXCLUDED);
    }

    @Test
    @DisplayName("Content-Length 가 상한을 넘으면 래핑하지 않고 OVERSIZE 로 남긴다")
    void shouldOmitBodyAsOversize_whenContentLengthExceedsMax() throws Exception {
        // given
        MockHttpServletRequest request = jsonPost("/api/v1/records",
                "x".repeat(BODY_MAX_BYTES + 1).getBytes(StandardCharsets.UTF_8));
        AtomicReference<ServletRequest> passed = new AtomicReference<>();

        // when
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> passed.set(req));

        // then
        assertThat(passed.get()).isNotInstanceOf(ContentCachingRequestWrapper.class);
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.rawBody()).isNull();
        assertThat(event.bodyOmittedReason()).isEqualTo(BodyOmittedReason.OVERSIZE);
    }

    @Test
    @DisplayName("길이를 모르는 본문이 상한보다 작으면 그대로 캡처된다")
    void shouldCaptureChunkedBody_whenBelowMax() throws Exception {
        // given
        byte[] body = "x".repeat(BODY_MAX_BYTES - 1).getBytes(StandardCharsets.UTF_8);

        // when
        filter.doFilter(chunkedJsonPost(body), new MockHttpServletResponse(), readingChain());

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.rawBody()).isEqualTo(body);
        assertThat(event.bodyOmittedReason()).isNull();
    }

    @Test
    @DisplayName("길이를 모르는 본문이 정확히 상한 크기면 온전히 캡처된다")
    void shouldCaptureChunkedBody_whenExactlyMax() throws Exception {
        // given
        byte[] body = "x".repeat(BODY_MAX_BYTES).getBytes(StandardCharsets.UTF_8);

        // when
        filter.doFilter(chunkedJsonPost(body), new MockHttpServletResponse(), readingChain());

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.rawBody()).isEqualTo(body);
        assertThat(event.bodyOmittedReason()).isNull();
    }

    @Test
    @DisplayName("길이를 모르는 본문이 상한을 넘으면 TRUNCATED 로 남기고 본문은 버린다")
    void shouldOmitBodyAsTruncated_whenChunkedBodyExceedsMax() throws Exception {
        // given
        byte[] body = "x".repeat(BODY_MAX_BYTES + 1).getBytes(StandardCharsets.UTF_8);

        // when
        filter.doFilter(chunkedJsonPost(body), new MockHttpServletResponse(), readingChain());

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.rawBody()).isNull();
        assertThat(event.bodyOmittedReason()).isEqualTo(BodyOmittedReason.TRUNCATED);
    }

    @Test
    @DisplayName("컨트롤러가 본문을 읽지 않으면 UNREAD 로 남긴다")
    void shouldOmitBodyAsUnread_whenChainDoesNotReadBody() throws Exception {
        // given
        MockHttpServletRequest request = jsonPost("/api/v1/records", "{\"a\":1}".getBytes(StandardCharsets.UTF_8));

        // when
        filter.doFilter(request, new MockHttpServletResponse(),
                (req, res) -> ((HttpServletResponse) res).setStatus(401));

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.status()).isEqualTo(401);
        assertThat(event.rawBody()).isNull();
        assertThat(event.bodyOmittedReason()).isEqualTo(BodyOmittedReason.UNREAD);
    }

    @Test
    @DisplayName("Content-Length 0 인 JSON POST 는 본문도 사유도 없다")
    void shouldLeaveBodyAndReasonNull_whenJsonPostHasEmptyBody() throws Exception {
        // given
        MockHttpServletRequest request = jsonPost("/api/v1/records", new byte[0]);

        // when
        filter.doFilter(request, new MockHttpServletResponse(), readingChain());

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.rawBody()).isNull();
        assertThat(event.bodyOmittedReason()).isNull();
    }

    @Test
    @DisplayName("+json 계열 미디어 타입도 JSON 으로 캡처한다")
    void shouldCaptureBody_whenMergePatchJson() throws Exception {
        // given
        byte[] body = "{\"nickname\":\"new\"}".getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/v1/users/me");
        request.setContentType("application/merge-patch+json");
        request.setContent(body);

        // when
        filter.doFilter(request, new MockHttpServletResponse(), readingChain());

        // then
        assertThat(publishedEvent().rawBody()).isEqualTo(body);
    }

    @Test
    @DisplayName("multipart·form·Content-Type 없는 본문은 래핑하지 않고 NOT_JSON 으로 남긴다")
    void shouldOmitBodyAsNotJson_whenBodyIsNotJson() throws Exception {
        // given
        MockHttpServletRequest multipart = new MockHttpServletRequest("POST", "/api/v1/crews/1/checkins");
        multipart.setContentType("multipart/form-data; boundary=abc");
        multipart.setContent("--abc--".getBytes(StandardCharsets.UTF_8));

        MockHttpServletRequest form = new MockHttpServletRequest("POST", "/api/v1/records");
        form.setContentType("application/x-www-form-urlencoded");
        form.setContent("a=1".getBytes(StandardCharsets.UTF_8));

        MockHttpServletRequest untyped = new MockHttpServletRequest("POST", "/api/v1/records");
        untyped.setContent("raw".getBytes(StandardCharsets.UTF_8));

        List<ServletRequest> passed = new ArrayList<>();
        FilterChain chain = (req, res) -> passed.add(req);

        // when
        filter.doFilter(multipart, new MockHttpServletResponse(), chain);
        filter.doFilter(form, new MockHttpServletResponse(), chain);
        filter.doFilter(untyped, new MockHttpServletResponse(), chain);

        // then
        assertThat(passed).containsExactly(multipart, form, untyped);
        ArgumentCaptor<RequestTrackedEvent> captor = ArgumentCaptor.forClass(RequestTrackedEvent.class);
        then(eventPublisher).should(times(3)).publishEvent(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(RequestTrackedEvent::bodyOmittedReason)
                .containsOnly(BodyOmittedReason.NOT_JSON);
    }

    @Test
    @DisplayName("인증된 요청은 사용자 ID 와 역할이 채워진다")
    void shouldFillUserIdAndRole_whenAuthenticated() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        FilterChain chain = (req, res) -> authenticateAs(7L, Role.USER);

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.userId()).isEqualTo(7L);
        assertThat(event.role()).isEqualTo("USER");
    }

    @Test
    @DisplayName("체인에서 예외가 새어 나오면 500 으로 기록하고 예외는 그대로 던지며 MDC 를 비운다")
    void shouldPublishAsServerErrorAndRethrow_whenChainThrows() {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records");
        FilterChain chain = (req, res) -> {
            throw new ServletException("boom");
        };

        // when
        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), chain))
                .isInstanceOf(ServletException.class);

        // then
        assertThat(publishedEvent().status()).isEqualTo(500);
        assertThat(MDC.get(RequestTrackingFilter.MDC_REQUEST_ID)).isNull();
    }

    @Test
    @DisplayName("4xx 를 이미 세운 뒤 예외가 새어 나오면 그 상태를 유지한다")
    void shouldKeepClientErrorStatus_whenChainThrowsAfterSettingStatus() {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records");
        FilterChain chain = (req, res) -> {
            ((HttpServletResponse) res).setStatus(403);
            throw new ServletException("after status");
        };

        // when
        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), chain))
                .isInstanceOf(ServletException.class);

        // then
        assertThat(publishedEvent().status()).isEqualTo(403);
    }

    @Test
    @DisplayName("이벤트 발행이 실패해도 요청은 정상 처리된다")
    void shouldNotFailRequest_whenPublisherThrows() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records");
        willThrow(new IllegalStateException("publisher down")).given(eventPublisher).publishEvent(any(Object.class));
        CountingChain chain = new CountingChain();

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(chain.calls).isEqualTo(1);
        assertThat(MDC.get(RequestTrackingFilter.MDC_REQUEST_ID)).isNull();
    }

    @Test
    @DisplayName("요청 ID 는 응답 헤더와 처리 중 MDC 에 노출되고 처리 후 MDC 에서 제거된다")
    void shouldExposeRequestIdAndClearMdc_whenHandled() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcDuringChain = new AtomicReference<>();
        FilterChain chain = (req, res) -> mdcDuringChain.set(MDC.get(RequestTrackingFilter.MDC_REQUEST_ID));

        // when
        filter.doFilter(request, response, chain);

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(response.getHeader("X-Request-Id")).isEqualTo(event.requestId());
        assertThat(mdcDuringChain.get()).isEqualTo(event.requestId());
        assertThat(MDC.get(RequestTrackingFilter.MDC_REQUEST_ID)).isNull();
    }

    @Test
    @DisplayName("User-Agent 는 255자, 클라이언트 메타 값은 64자로 자르고 설정된 헤더만 담는다")
    void shouldTruncateHeadersAndCollectClientMeta_whenHeadersPresent() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records");
        request.addHeader("User-Agent", "u".repeat(300));
        request.addHeader("X-App-Version", "v".repeat(100));
        request.addHeader("X-Unknown", "ignored");

        // when
        filter.doFilter(request, new MockHttpServletResponse(), new CountingChain());

        // then
        RequestTrackedEvent event = publishedEvent();
        assertThat(event.userAgent()).hasSize(255);
        assertThat(event.clientMeta()).containsOnlyKeys("X-App-Version");
        assertThat(event.clientMeta().get("X-App-Version")).hasSize(64);
    }

    private RequestTrackedEvent publishedEvent() {
        ArgumentCaptor<RequestTrackedEvent> captor = ArgumentCaptor.forClass(RequestTrackedEvent.class);
        then(eventPublisher).should().publishEvent(captor.capture());
        return captor.getValue();
    }

    private static MockHttpServletRequest jsonPost(String uri, byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setContentType("application/json;charset=UTF-8");
        request.setContent(body);
        return request;
    }

    private static HttpServletRequest chunkedJsonPost(byte[] body) {
        return withoutContentLength(jsonPost("/api/v1/records", body));
    }

    private static FilterChain readingChain() {
        return (req, res) -> {
            req.getInputStream().readAllBytes();
            ((HttpServletResponse) res).setStatus(200);
        };
    }

    private static HttpServletRequest withoutContentLength(HttpServletRequest request) {
        return new HttpServletRequestWrapper(request) {
            @Override
            public int getContentLength() {
                return -1;
            }

            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
    }

    private static void authenticateAs(long userId, Role role) {
        AuthenticatedUser user = new AuthenticatedUser(userId, role, true, "jti", Instant.now().plusSeconds(60));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private static class CountingChain implements FilterChain {
        private int calls;

        @Override
        public void doFilter(ServletRequest request, ServletResponse response) throws IOException, ServletException {
            calls++;
        }
    }
}
