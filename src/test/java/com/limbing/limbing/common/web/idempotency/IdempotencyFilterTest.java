package com.limbing.limbing.common.web.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.limbing.limbing.common.security.internal.auth.AuthenticatedUser;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Acquired;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;

@ExtendWith(MockitoExtension.class)
@DisplayName("IdempotencyFilter 단위 테스트")
class IdempotencyFilterTest {

    private static final long USER_ID = 7L;
    private static final IdempotencyProperties PROPERTIES = new IdempotencyProperties(
            true, 64, Duration.ofSeconds(30), Duration.ofHours(24), 1024, 100);

    @Mock
    private IdempotencyReservationService reservationService;

    private final AtomicReference<ServletRequest> forwarded = new AtomicReference<>();
    private final AtomicReference<byte[]> bodySeenByHandler = new AtomicReference<>();
    private final FilterChain chain = (request, response) -> {
        forwarded.set(request);
        bodySeenByHandler.set(request.getInputStream().readAllBytes());
    };

    @BeforeEach
    void authenticate() {
        AuthenticatedUser user = new AuthenticatedUser(USER_ID, null, true, "jti", null);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("multipart 본문은 키가 있어도 읽지 않고 같은 요청 그대로 넘긴다")
    void shouldPassMultipartUntouched_whenKeyPresent() throws Exception {
        // given
        byte[] upload = "--b\r\nContent-Disposition: form-data; name=\"image\"\r\n\r\nIMG\r\n--b--\r\n"
                .getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest request = requestWith("multipart/form-data; boundary=b", upload);

        // when
        filter().doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(forwarded.get()).isSameAs(request);
        assertThat(bodySeenByHandler.get()).isEqualTo(upload);
        assertThat(request.getAttribute(IdempotencyFilter.RESERVED_ATTRIBUTE)).isNull();
        verifyNoInteractions(reservationService);
    }

    @Test
    @DisplayName("폼 본문은 키가 있어도 읽지 않고 같은 요청 그대로 넘긴다")
    void shouldPassFormUntouched_whenKeyPresent() throws Exception {
        // given
        byte[] form = "a=1&b=2".getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest request = requestWith(MediaType.APPLICATION_FORM_URLENCODED_VALUE, form);

        // when
        filter().doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(forwarded.get()).isSameAs(request);
        assertThat(bodySeenByHandler.get()).isEqualTo(form);
        verifyNoInteractions(reservationService);
    }

    @Test
    @DisplayName("charset 이 붙은 JSON 본문은 지문을 만들어 선점하고 핸들러는 같은 본문을 다시 읽는다")
    void shouldReserveAndReplayBodyToHandler_whenJsonWithCharset() throws Exception {
        // given
        byte[] json = "{\"climbDate\":\"2026-10-14\"}".getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest request = requestWith("application/json;charset=UTF-8", json);
        String fingerprint = RequestFingerprint.of("PUT", "/api/v1/workouts/1", null, json);
        given(reservationService.reserve(eq(USER_ID), eq("k-1"), eq(fingerprint), any()))
                .willReturn(new Acquired(3L));

        // when
        filter().doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(forwarded.get()).isNotSameAs(request);
        assertThat(bodySeenByHandler.get()).isEqualTo(json);
        assertThat(request.getAttribute(IdempotencyFilter.RESERVED_ATTRIBUTE)).isEqualTo(Boolean.TRUE);
        then(reservationService).should().complete(eq(3L), anyInt(), any(), any());
    }

    private IdempotencyFilter filter() {
        return new IdempotencyFilter(reservationService, PROPERTIES);
    }

    private static MockHttpServletRequest requestWith(String contentType, byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/v1/workouts/1");
        request.addHeader(IdempotencyFilter.HEADER_NAME, "k-1");
        request.setContentType(contentType);
        request.setContent(body);
        return request;
    }
}
