package com.limbing.limbing.common.web.idempotency;

import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.limbing.limbing.common.exception.BusinessException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/** [INTERNAL] {@link IdempotencyKeyRequired} 핸들러가 키를 선점하지 못한 요청을 받지 않게 한다. */
@RequiredArgsConstructor
class IdempotencyKeyRequiredInterceptor implements HandlerInterceptor {

    private final IdempotencyProperties properties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method) || !method.hasMethodAnnotation(IdempotencyKeyRequired.class)) {
            return true;
        }
        if (request.getHeader(IdempotencyFilter.HEADER_NAME) == null) {
            throw new BusinessException(IdempotencyErrorType.IDEMPOTENCY_KEY_REQUIRED);
        }
        // 헤더만 있고 선점 표시가 없으면 필터가 본문 형식 때문에 건너뛴 요청이다. 보호 없이 실행되면 안 된다.
        if (properties.enabled() && request.getAttribute(IdempotencyFilter.RESERVED_ATTRIBUTE) == null) {
            throw new BusinessException(IdempotencyErrorType.IDEMPOTENCY_UNSUPPORTED_MEDIA_TYPE);
        }
        return true;
    }
}
