package com.limbing.limbing.common.web.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import com.limbing.limbing.common.exception.BusinessException;

@DisplayName("IdempotencyKeyRequiredInterceptor 단위 테스트")
class IdempotencyKeyRequiredInterceptorTest {

    @Test
    @DisplayName("필수 핸들러에 헤더가 없으면 400")
    void shouldRejectAsRequired_whenHeaderMissing() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/x");

        // when & then
        assertThatThrownBy(() -> interceptor(true).preHandle(request, new MockHttpServletResponse(), requiredHandler()))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).errorType())
                        .isEqualTo(IdempotencyErrorType.IDEMPOTENCY_KEY_REQUIRED));
    }

    @Test
    @DisplayName("헤더는 있지만 필터가 본문 형식 때문에 건너뛰어 선점하지 못했으면 415")
    void shouldRejectAsUnsupported_whenHeaderPresentButNotReserved() throws Exception {
        // given
        MockHttpServletRequest request = withKey();

        // when & then
        assertThatThrownBy(() -> interceptor(true).preHandle(request, new MockHttpServletResponse(), requiredHandler()))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).errorType())
                        .isEqualTo(IdempotencyErrorType.IDEMPOTENCY_UNSUPPORTED_MEDIA_TYPE));
    }

    @Test
    @DisplayName("필터가 키를 선점한 요청은 통과한다")
    void shouldPass_whenReserved() throws Exception {
        // given
        MockHttpServletRequest request = withKey();
        request.setAttribute(IdempotencyFilter.RESERVED_ATTRIBUTE, Boolean.TRUE);

        // when & then
        assertThat(interceptor(true).preHandle(request, new MockHttpServletResponse(), requiredHandler())).isTrue();
    }

    @Test
    @DisplayName("멱등 처리가 꺼져 있으면 선점 표시 없이도 통과한다")
    void shouldPass_whenIdempotencyDisabled() throws Exception {
        // given
        MockHttpServletRequest request = withKey();

        // when & then
        assertThat(interceptor(false).preHandle(request, new MockHttpServletResponse(), requiredHandler())).isTrue();
    }

    private static IdempotencyKeyRequiredInterceptor interceptor(boolean enabled) {
        return new IdempotencyKeyRequiredInterceptor(new IdempotencyProperties(
                enabled, 64, Duration.ofSeconds(30), Duration.ofHours(24), 1024, 100));
    }

    private static MockHttpServletRequest withKey() {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/x");
        request.addHeader(IdempotencyFilter.HEADER_NAME, "k-1");
        return request;
    }

    private static HandlerMethod requiredHandler() throws NoSuchMethodException {
        return new HandlerMethod(new Handlers(), Handlers.class.getDeclaredMethod("required"));
    }

    static class Handlers {
        @IdempotencyKeyRequired
        void required() {
        }
    }
}
