package com.limbing.limbing.common.security.filter;

import java.io.IOException;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 관리자 화면의 CSRF 토큰을 본문을 그리기 전에 확정한다.
 *
 * <p>토큰은 지연 생성이다 — 누군가 읽을 때 만들어지고, 그때 응답에 {@code Set-Cookie: XSRF-TOKEN}
 * 이 붙는다. 화면에서 그 "누군가"는 Thymeleaf 가 첫 폼을 만나 {@code _csrf} 히든 인풋을 박는
 * 순간이다. 그런데 HTTP 응답은 헤더가 본문보다 먼저 나가고, 톰캣은 본문이 버퍼(기본 8KB)를
 * 채우면 헤더와 함께 내보내 버린다. 첫 폼이 그 8KB 뒤에 있으면 응답은 이미 커밋된 뒤라
 * 쿠키가 예외도 로그도 없이 버려진다. 브라우저는 토큰을 받지 못하고, 그 화면에서 누르는
 * 모든 저장이 CSRF 로 거부된다 — 화면상으로는 로그인이 풀린 것처럼 보인다.
 *
 * <p>그래서 순서를 바꾼다. 본문을 한 바이트도 쓰기 전인 여기서 토큰을 한 번 읽어 쿠키를
 * 확정시킨다. 화면이 얼마나 커지든, 첫 폼이 어디에 있든 상관없어진다.
 *
 * <p>CSRF 를 끄지 않은 체인에만 끼운다. 토큰이 없으면(=CSRF 비활성) 아무 일도 하지 않는다.
 *
 * <p>놓이는 자리에 제약이 셋 있고, 어기면 예외 없이 그저 no-op 이 된다.
 * <ul>
 *   <li>{@code CsrfFilter} 보다 뒤 — 그래야 요청 속성에 {@code CsrfToken} 이 있다.</li>
 *   <li>{@code SessionManagementFilter} 보다 뒤 — 세션 인증 전략이 토큰을 갈아끼울 수 있는 마지막
 *       지점이다. 그보다 앞에서 확정한 토큰은 뒤에서 지워지고 새 토큰은 다시 지연으로 돌아간다.</li>
 *   <li>{@code DispatcherServlet} 보다 앞 — 본문이 나가기 전이어야 한다.</li>
 * </ul>
 */
public class EagerCsrfTokenFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken != null) {
            // 반환값은 쓰지 않는다. 읽는 행위 자체가 토큰을 만들고 쿠키를 응답에 붙인다.
            csrfToken.getToken();
        }
        filterChain.doFilter(request, response);
    }
}
