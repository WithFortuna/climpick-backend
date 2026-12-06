package com.limbing.limbing.common.security.internal.auth;

import java.util.Arrays;
import java.util.Map;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.session.SessionManagementFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.limbing.limbing.common.security.filter.EagerCsrfTokenFilter;
import com.limbing.limbing.common.security.filter.ExceptionHandlerFilter;
import com.limbing.limbing.common.security.filter.JwtVerificationFilter;
import com.limbing.limbing.common.security.filter.OnboardingAuthorizationFilter;
import com.limbing.limbing.common.web.idempotency.IdempotencyFilter;
import com.limbing.limbing.common.web.tracking.RequestTrackingFilter;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(JwtProperties.class)
@RequiredArgsConstructor
class SecurityConfig {
    private static final String[] ADMIN_PAGE_PATHS = { "/admin/**" };

    // API 명세는 외부에 노출하지 않는다. UI 화면만 막으면 명세 JSON(/v3/api-docs, /springwolf/docs)이
    // 그대로 새므로 명세와 UI 를 함께 관리자 체인에 둔다. 관리자 쿠키가 path=/ 라 로그인 한 번으로 다 열린다.
    private static final String[] SWAGGER_PATHS = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/v3/api-docs.yaml"
    };

    // AsyncAPI 명세·UI·정적 자원이 전부 이 아래에 있고, 정적 파일명은 빌드 해시라 열거하지 않는다.
    private static final String[] SPRINGWOLF_ASYNC_PATHS = { "/springwolf/**" };

    private static final String[] HEALTH_CHECK_PATHS = {
            "/actuator/health",
            "/actuator/health/**"
    };

    // Prometheus 스크래핑 엔드포인트 (인증 없이 메트릭 수집 허용)
    private static final String[] MONITORING_PATHS = {
            "/actuator/prometheus"
    };

    // 런타임 로그 레벨 조회·변경. 변경은 재시작 시 원복되며 관리자만 호출한다.
    private static final String[] LOGGER_PATHS = {
            "/actuator/loggers",
            "/actuator/loggers/**"
    };

    private static final String[] ERROR_PATHS = { "/error" };

    private static final Map<HttpMethod, String[]> notNeedToAuthenticated = Map.of(
        HttpMethod.POST, new String[] {
            "/api/v1/auth/nonce",
            "/api/v1/auth/social-login",
            "/api/v1/auth/signup",
            "/api/v1/auth/login",
            "/api/v1/auth/reissue",
            "/api/v1/auth/admin-login",
            "/api/v1/auth/withdrawn/recover",
            "/api/v1/auth/withdrawn/restart",
            "/api/v1/auth/suspended/withdraw",
            "/api/v2/auth/social-login",
            "/api/v2/auth/signup",
            "/api/v2/auth/login"
        },
        HttpMethod.GET, new String[] {
            "/api/v1/records/search",
            "/api/v1/share/records/*",
            "/api/v1/app-versions/check"
        }
    );

    private final ExceptionHandlerFilter exceptionHandlerFilter;
    private final JwtVerificationFilter jwtVerificationFilter;
    private final OnboardingAuthorizationFilter onboardingAuthorizationFilter;
    private final RequestTrackingFilter requestTrackingFilter;
    private final IdempotencyFilter idempotencyFilter;
    @Qualifier("handlerExceptionResolver")
    private final HandlerExceptionResolver handlerExceptionResolver;

    @Bean
    @Order(1)
    public SecurityFilterChain adminPageFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher(concat(ADMIN_PAGE_PATHS, SWAGGER_PATHS, SPRINGWOLF_ASYNC_PATHS))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        // 기본 전략(CsrfAuthenticationStrategy)은 "로그인 시 1회" 토큰을 교체하도록 만들어졌다.
                        // 이 체인은 무상태라 SessionManagementFilter 가 매 요청을 새 로그인으로 판정해,
                        // 의도대로 동작한 적이 없고 요청마다 토큰을 갈아엎는다. 교체 후반부(재생성)는 지연
                        // 실행이라 응답 커밋 뒤로 밀리면 유실되고, 삭제만 남아 다음 POST 가 전부 거부된다.
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()))
                .anonymous(anonymous -> anonymous.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/admin/login").permitAll()
                        .anyRequest().hasRole("ADMIN")
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, authException) ->
                                response.sendRedirect("/admin/login"))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                response.sendRedirect("/admin/login"))
                )
                // 화면을 그리기 전에 CSRF 쿠키를 확정한다. 첫 폼이 톰캣 응답 버퍼 뒤로 밀리면
                // 그때 붙이는 Set-Cookie 가 조용히 버려져, 이 화면의 모든 저장이 거부된다.
                // 세션 인증 전략이 토큰을 갈아끼울 수 있는 마지막 지점(SessionManagementFilter) 뒤에 둔다 —
                // 그보다 앞에 두면 확정한 토큰을 뒤에서 되돌려, 필터가 있어도 없는 것과 같아진다.
                .addFilterAfter(new EagerCsrfTokenFilter(), SessionManagementFilter.class)
                .addFilterBefore(exceptionHandlerFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(jwtVerificationFilter, ExceptionHandlerFilter.class);

        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .anonymous(anonymous -> anonymous.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, notNeedToAuthenticated.get(HttpMethod.POST)).permitAll()
                        .requestMatchers(HttpMethod.GET, notNeedToAuthenticated.get(HttpMethod.GET)).permitAll()
                        .requestMatchers(HEALTH_CHECK_PATHS).permitAll()
                        .requestMatchers(MONITORING_PATHS).permitAll()
                        .requestMatchers(ERROR_PATHS).permitAll()
                        .requestMatchers(LOGGER_PATHS).hasRole("ADMIN")
                        // WebSocket 핸드셰이크. 인증은 STOMP CONNECT 프레임에서 수행한다 (chat 모듈 StompAuthChannelInterceptor).
                        .requestMatchers("/ws/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, authException) ->
                                handlerExceptionResolver.resolveException(request, response, null, authException))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                handlerExceptionResolver.resolveException(request, response, null, accessDeniedException))
                )
                .addFilterBefore(exceptionHandlerFilter, UsernamePasswordAuthenticationFilter.class)
                // ExceptionHandlerFilter 보다 앞이어야 JWT 실패(401)도 기록되고, 체인 안이어야
                // chain 반환 후에도 SecurityContext 가 살아 있어 principal 을 읽을 수 있다.
                .addFilterBefore(requestTrackingFilter, ExceptionHandlerFilter.class)
                .addFilterAfter(jwtVerificationFilter, ExceptionHandlerFilter.class)
                .addFilterAfter(onboardingAuthorizationFilter, JwtVerificationFilter.class)
                // 인증·온보딩 판정 뒤에 둔다 — 키는 사용자 단위로 스코프되고, 거절될 요청이 키를 선점하면 안 된다.
                .addFilterAfter(idempotencyFilter, OnboardingAuthorizationFilter.class);

        return http.build();
    }

    private static String[] concat(String[]... groups) {
        return Arrays.stream(groups).flatMap(Arrays::stream).toArray(String[]::new);
    }
}
