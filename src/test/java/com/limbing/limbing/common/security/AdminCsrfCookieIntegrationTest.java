package com.limbing.limbing.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.limbing.limbing.support.InfraContainerSupport;

/**
 * 관리자 화면의 CSRF 토큰이 실제로 브라우저까지 도달하고, 그 뒤로도 살아남는지 확인한다.
 *
 * <p>이 테스트만 MockMvc 가 아니라 진짜 서블릿 컨테이너로 띄운다. 잡으려는 고장이
 * <strong>응답 커밋</strong>에서 나기 때문이다 — 토큰은 화면을 그리다 첫 폼을 만나야 만들어지는데,
 * 그전에 본문이 톰캣 응답 버퍼(기본 8KB)를 채우면 헤더가 이미 나가버려 {@code Set-Cookie} 가
 * 예외도 로그도 없이 사라진다. MockMvc 의 응답은 커밋되지 않아 이 고장을 재현하지 못한다.
 *
 * <p>미인증 화면(로그인)과 인증 화면(암장 목록)을 따로 본다. 인증 경로에서만 도는 장치가 있다 —
 * {@code SessionManagementFilter} 가 매 요청을 새 로그인으로 판정해 세션 인증 전략을 부르고,
 * 기본 전략은 CSRF 토큰을 지운 뒤 지연 재생성으로 돌려놓는다. 재생성이 커밋 뒤로 밀리면 삭제만
 * 남는다. 미인증 테스트만으로는 이 경로를 한 번도 타지 않아, 통과하고도 운영이 깨져 있었다.
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminCsrfCookieIntegrationTest extends InfraContainerSupport {

    private static final String CSRF_COOKIE_NAME = "XSRF-TOKEN";
    private static final String ADMIN_COOKIE_NAME = AdminAuthCookie.NAME;
    /** 톰캣 응답 버퍼 기본값. 본문이 이만큼 나가면 헤더는 이미 확정된 뒤다. */
    private static final int RESPONSE_BUFFER_BYTES = 8192;

    private static final String SUFFIX = UUID.randomUUID().toString().substring(0, 8);
    /** users.nickname 은 VARCHAR(20) + UNIQUE 라, 고유성을 지키면서 길이 안에 들어가야 한다. */
    private static final String NICKNAME = "csrf-admin-" + SUFFIX;
    private static final String LOGIN_ID = "csrf-admin-" + SUFFIX;
    private static final String PASSWORD = "csrf-admin-password";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long adminUserId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO users (nickname, role, account_status, is_onboarded) "
                + "VALUES (?, 'ADMIN', 'ACTIVE', true)", NICKNAME);
        adminUserId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM users WHERE nickname = ?", Long.class, NICKNAME);
        jdbcTemplate.update("INSERT INTO admin_credentials (user_id, login_id, password_hash) VALUES (?, ?, ?)",
                adminUserId, LOGIN_ID, passwordEncoder.encode(PASSWORD));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM admin_credentials WHERE user_id = ?", adminUserId);
        jdbcTemplate.update("DELETE FROM user_stats WHERE user_id = ?", adminUserId);
        jdbcTemplate.update("DELETE FROM users WHERE user_id = ?", adminUserId);
    }

    @Test
    @DisplayName("관리자 화면은 본문이 응답 버퍼보다 커도 CSRF 쿠키를 내려준다")
    void shouldIssueCsrfCookie_whenPageIsLargerThanResponseBuffer() throws Exception {
        CookieJar jar = new CookieJar();
        HttpResponse<String> page = get("/admin/login", jar);

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(jar.get(CSRF_COOKIE_NAME)).isNotBlank();
        // 폼이 버퍼 뒤에 있어야 이 테스트가 실제로 무언가를 지킨다. 앞으로 당겨졌다면
        // 통과해도 의미가 없으므로, 조건이 유지되는지 함께 본다.
        assertThat(bytesBefore(page.body(), "_csrf")).isGreaterThan(RESPONSE_BUFFER_BYTES);
    }

    @Test
    @DisplayName("화면이 실어 보낸 토큰으로 POST 하면 CSRF 를 통과한다")
    void shouldPassCsrfCheck_whenPostingWithRenderedToken() throws Exception {
        CookieJar jar = new CookieJar();
        HttpResponse<String> page = get("/admin/login", jar);

        HttpResponse<String> response = postForm("/admin/login", jar, Map.of(
                "loginId", "csrf-probe-not-an-admin",
                "password", "csrf-probe-wrong-password",
                "_csrf", csrfFieldOf(page.body())));

        // CSRF 에 막히면 /admin/login, 통과하면 자격 증명이 틀려 /admin/login?error 로 간다.
        // 화면상 증상이 똑같아 구분되지 않으므로, 이 둘을 가르는 것이 이 단언의 목적이다.
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).get()
                .asString().endsWith("/admin/login?error");
    }

    @Test
    @DisplayName("로그인한 뒤 관리자 화면을 열어도 CSRF 쿠키가 지워지지 않고 다음 저장이 통과한다")
    void shouldKeepCsrfCookieAlive_whenAuthenticatedPageRendered() throws Exception {
        CookieJar jar = new CookieJar();
        HttpResponse<String> loginPage = get("/admin/login", jar);
        postForm("/admin/login", jar, Map.of(
                "loginId", LOGIN_ID,
                "password", PASSWORD,
                "_csrf", csrfFieldOf(loginPage.body())));
        assertThat(jar.get(ADMIN_COOKIE_NAME)).as("로그인이 되어야 인증 경로를 볼 수 있다").isNotBlank();

        // when: 인증된 상태로 관리자 화면을 연다 — 여기서 세션 인증 전략이 돈다
        HttpResponse<String> gymsPage = get("/admin/gyms", jar);

        // then: 토큰이 지워지지 않았다. 지워졌다면 Set-Cookie 가 빈 값으로 내려와 jar 에서 빠진다.
        assertThat(gymsPage.statusCode()).isEqualTo(200);
        assertThat(jar.get(CSRF_COOKIE_NAME))
                .as("인증 화면을 연 뒤에도 XSRF-TOKEN 쿠키가 살아 있어야 한다")
                .isNotBlank();

        // and: 그 화면이 실어 보낸 토큰으로 저장하면 통과한다. 이름이 비어 있어 컨트롤러가 flash 에러로
        // 되돌리므로 데이터 부작용이 없고, CSRF 거부(/admin/login)와는 Location 으로 갈린다.
        HttpResponse<String> save = postForm("/admin/gyms", jar, Map.of(
                "gymJson", "{}",
                "_csrf", csrfFieldOf(gymsPage.body())));
        assertThat(save.statusCode()).isEqualTo(302);
        assertThat(save.headers().firstValue("Location")).get()
                .asString().endsWith("/admin/gyms");
    }

    private HttpClient client() {
        return HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpResponse<String> get(String path, CookieJar jar) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).GET();
        jar.attachTo(request);
        HttpResponse<String> response = client().send(request.build(), HttpResponse.BodyHandlers.ofString());
        jar.absorb(response);
        return response;
    }

    private HttpResponse<String> postForm(String path, CookieJar jar, Map<String, String> form) throws Exception {
        String body = form.entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        jar.attachTo(request);
        HttpResponse<String> response = client().send(request.build(), HttpResponse.BodyHandlers.ofString());
        jar.absorb(response);
        return response;
    }

    private String csrfFieldOf(String html) {
        int fieldAt = html.indexOf("name=\"_csrf\"");
        assertThat(fieldAt).isNotNegative();
        int valueStart = html.indexOf("value=\"", fieldAt) + "value=\"".length();
        return html.substring(valueStart, html.indexOf('"', valueStart));
    }

    private int bytesBefore(String html, String marker) {
        return html.substring(0, html.indexOf(marker)).getBytes(StandardCharsets.UTF_8).length;
    }

    /**
     * 브라우저의 쿠키 저장소를 흉내 낸다. {@code Set-Cookie} 를 받아 이름별로 덮어쓰고, 값이 비면
     * 지운다 — 서버가 토큰을 삭제하면 여기서 사라지므로, 삭제 여부를 이 저장소의 상태로 읽는다.
     */
    private static final class CookieJar {

        private final Map<String, String> cookies = new LinkedHashMap<>();

        void absorb(HttpResponse<?> response) {
            for (String header : response.headers().allValues("set-cookie")) {
                String pair = header.split(";", 2)[0];
                int eq = pair.indexOf('=');
                String name = pair.substring(0, eq);
                String value = pair.substring(eq + 1);
                if (value.isEmpty()) {
                    cookies.remove(name);
                } else {
                    cookies.put(name, value);
                }
            }
        }

        void attachTo(HttpRequest.Builder request) {
            if (cookies.isEmpty()) {
                return;
            }
            request.header("Cookie", cookies.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("; ")));
        }

        String get(String name) {
            return cookies.get(name);
        }
    }
}
