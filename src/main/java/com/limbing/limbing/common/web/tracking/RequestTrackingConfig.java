package com.limbing.limbing.common.web.tracking;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RequestTrackingProperties.class)
class RequestTrackingConfig {

    // @Component 필터는 Boot 가 서블릿 컨테이너에도 등록한다. 시큐리티 체인 밖에서 돌면 principal 을
    // 읽을 수 없으므로 서블릿 등록은 끄고 SecurityConfig 가 체인 안에 넣은 것만 실행되게 한다.
    @Bean
    FilterRegistrationBean<RequestTrackingFilter> requestTrackingFilterRegistration(RequestTrackingFilter filter) {
        FilterRegistrationBean<RequestTrackingFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
