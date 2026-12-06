package com.limbing.limbing.common.security.filter;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.common.security.internal.error.SecurityErrorType;
import com.limbing.limbing.common.security.internal.auth.AuthenticatedUser;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
/**
 * 필터링 대싱:
 *  (기존 사용자 && 온보딩 미실시 사용자) && (온보딩 전에 허용되지 않은 경로에 요청을 날림)
 */
@Component
public class OnboardingAuthorizationFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication(); //TODO: 시큐리티컨텍스트에서 인증객체를 가져오는건 비싼작업. GC로 인한 메모리 변화 추적이 필요
        return notRegisteredUser(authentication) || isAllowedBeforeOnboarding(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
		throws IOException, ServletException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (onboardedUser(authentication)) {
            filterChain.doFilter(request, response);
            return;
        } else {
            throw new BusinessException(SecurityErrorType.ONBOARDING_REQUIRED);
        }
    }

    private static boolean notRegisteredUser(Authentication authentication) {
        return authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser);
    }

    private boolean onboardedUser(Authentication authentication) {
        if (!(authentication.getPrincipal() instanceof AuthenticatedUser authenticatedUser)) {
            return false;
        }
        return authenticatedUser.onboarded();
    }

    private boolean isAllowedBeforeOnboarding(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String method = request.getMethod();
        return uriStartsWithAuth(uri)
            || onboardingRequest(uri, method)
            || userWithdrawRequest(uri, method)
            || gymSearchRequest(uri, method)
            || appVersionCheckRequest(uri, method)
            || optionsMehtod(method)
            || errorUri(uri);
    }

    private boolean errorUri(String uri) {
        return uri.equals("/error");
    }

    private boolean uriStartsWithAuth(String uri) {
        return uri.startsWith("/api/v1/auth/") || uri.startsWith("/api/v2/auth/");
    }

    private boolean optionsMehtod(String method) {
        return "OPTIONS".equalsIgnoreCase(method);
    }

    private boolean onboardingRequest(String uri, String method) {
        return (uri.equals("/api/v1/users/me/onboarding") || uri.equals("/api/v2/users/me/onboarding"))
                && "PATCH".equalsIgnoreCase(method);
    }

    private boolean userWithdrawRequest(String uri, String method) {
        return (uri.equals("/api/v1/users/me") || uri.equals("/api/v2/users/me"))
                && "DELETE".equalsIgnoreCase(method);
    }

    private boolean appVersionCheckRequest(String uri, String method) {
        return uri.equals("/api/v1/app-versions/check") && "GET".equalsIgnoreCase(method);
    }

    private boolean gymSearchRequest(String uri, String method) {
        if (!"GET".equalsIgnoreCase(method)) {
            return false;
        }
        return uri.equals("/api/v1/gyms/search")
            || uri.equals("/api/v1/gyms/regions")
            || uri.equals("/api/v1/gyms/map-view");
    }
}
