package com.limbing.limbing.common.security.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.common.security.AdminAuthCookie;
import com.limbing.limbing.common.security.internal.auth.AuthenticatedUser;
import com.limbing.limbing.common.security.internal.auth.JwtTokenParser;
import com.limbing.limbing.common.security.internal.auth.Role;

import jakarta.servlet.http.Cookie;

@ExtendWith(MockitoExtension.class)
class JwtVerificationFilterTest {

    @Mock
    private JwtTokenParser jwtTokenParser;

    private JwtVerificationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtVerificationFilter(jwtTokenParser);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("유효한 관리자 쿠키 토큰이 있으면 인증 컨텍스트가 채워진다")
    void shouldAuthenticate_whenCookieTokenValid() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(AdminAuthCookie.NAME, "cookie-token"));
        given(jwtTokenParser.parseAccessToken("cookie-token")).willReturn(adminUser());

        // when
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        // then
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(((AuthenticatedUser) authentication.getPrincipal()).role()).isEqualTo(Role.ADMIN);
    }

    @Test
    @DisplayName("쿠키 토큰이 유효하지 않으면 예외 없이 미인증 상태로 계속 진행한다")
    void shouldContinueUnauthenticated_whenCookieTokenInvalid() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(AdminAuthCookie.NAME, "expired-token"));
        given(jwtTokenParser.parseAccessToken("expired-token"))
                .willThrow(new BadCredentialsException("expired"));
        MockFilterChain chain = new MockFilterChain();

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    @DisplayName("헤더와 쿠키가 모두 있으면 헤더 토큰을 우선한다")
    void shouldPreferHeaderToken_whenBothPresent() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer header-token");
        request.setCookies(new Cookie(AdminAuthCookie.NAME, "cookie-token"));
        given(jwtTokenParser.parseAccessToken("header-token")).willReturn(adminUser());

        // when
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    @DisplayName("헤더 토큰이 유효하지 않으면 기존과 동일하게 예외가 발생한다")
    void shouldThrowBusinessException_whenHeaderTokenInvalid() {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer bad-token");
        given(jwtTokenParser.parseAccessToken("bad-token"))
                .willThrow(new BadCredentialsException("invalid"));

        // when & then
        assertThatThrownBy(() ->
                filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain()))
                .isInstanceOf(BusinessException.class);
    }

    private AuthenticatedUser adminUser() {
        return new AuthenticatedUser(1L, Role.ADMIN, true, "jti", Instant.now().plusSeconds(600));
    }
}
