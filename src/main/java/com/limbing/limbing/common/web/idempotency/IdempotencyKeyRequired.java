package com.limbing.limbing.common.web.idempotency;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 핸들러에 붙이면 {@code Idempotency-Key} 헤더가 없는 요청을 400 으로 거절한다.
 *
 * <p>필터는 헤더가 있을 때만 동작하므로, 재전송이 데이터를 오염시키는 엔드포인트는 이 어노테이션으로 헤더를 강제한다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface IdempotencyKeyRequired {
}
