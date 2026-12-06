package com.limbing.limbing.common.security.filter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.common.exception.CommonErrorType;
import com.limbing.limbing.common.security.AdminAuthCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import com.limbing.limbing.common.security.internal.auth.AuthenticatedUser;
import com.limbing.limbing.common.security.internal.auth.JwtTokenParser;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JwtVerificationFilter extends OncePerRequestFilter {
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String APP_VERSION_CHECK_PATH = "/api/v1/app-versions/check";

    private final JwtTokenParser jwtTokenParser;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String headerToken = extractHeaderToken(request);
        String token = headerToken != null ? headerToken : extractCookieToken(request);
        if (tokenNotSent(token)) {
            filterChain.doFilter(request, response);
            return;
        }
        try {
            AuthenticatedUser authenticatedUser = jwtTokenParser.parseAccessToken(token);
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    authenticatedUser,
                    null,
                    List.of(new SimpleGrantedAuthority(authenticatedUser.role().getKey()))
            );
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(request, response);
        } catch (BadCredentialsException e) {
            SecurityContextHolder.clearContext();
            if (invalidTokenFromCookie(headerToken)) {
                // 쿠키 토큰(관리자 페이지)의 만료·위조는 미인증으로 취급해
                // admin 체인의 entry point 가 로그인 페이지로 보내게 한다.
                filterChain.doFilter(request, response);
                return;
            }
            if (appVersionCheckRequest(request)) {
                // 앱 버전 확인은 토큰 재발급보다 먼저 돌아야 한다. 401 을 주면 로그인이 깨진 버전에
                // 강제 업데이트를 알릴 길이 없어지므로, 낡은 토큰은 버리고 익명으로 통과시킨다.
                filterChain.doFilter(request, response);
                return;
            }
            throw new BusinessException(CommonErrorType.UNAUTHORIZED, e);
        }
    }

    private static boolean appVersionCheckRequest(HttpServletRequest request) {
        return "GET".equalsIgnoreCase(request.getMethod())
                && APP_VERSION_CHECK_PATH.equals(request.getRequestURI());
    }

    private static boolean tokenNotSent(String token) {
        return token == null;
    }

    private static boolean invalidTokenFromCookie(String headerToken) {
        return headerToken == null;
    }

    private String extractHeaderToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length());
        }
        return null;
    }

    private String extractCookieToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(cookie -> AdminAuthCookie.NAME.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(null);
    }
}
