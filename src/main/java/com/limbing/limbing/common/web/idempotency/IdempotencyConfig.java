package com.limbing.limbing.common.web.idempotency;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableConfigurationProperties(IdempotencyProperties.class)
@RequiredArgsConstructor
class IdempotencyConfig implements WebMvcConfigurer {

    private final IdempotencyProperties properties;

    // @Component 필터는 Boot 가 서블릿 컨테이너에도 등록한다. 시큐리티 체인 밖에서 돌면 principal 이 없어
    // 키를 스코프할 수 없으므로 서블릿 등록은 끄고 SecurityConfig 가 체인 안에 넣은 것만 실행되게 한다.
    @Bean
    FilterRegistrationBean<IdempotencyFilter> idempotencyFilterRegistration(IdempotencyFilter filter) {
        FilterRegistrationBean<IdempotencyFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new IdempotencyKeyRequiredInterceptor(properties));
    }
}
