package com.limbing.limbing.common.web.idempotency;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.common.security.internal.auth.AuthenticatedUser;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Acquired;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.InProgress;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Mismatch;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Replay;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.ReplayWithoutBody;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] {@code Idempotency-Key} 헤더가 붙은 쓰기 요청의 재전송을 업무 코드 앞에서 끝낸다.
 *
 * <p>시큐리티 체인 안, JWT 인증 뒤에 선다 — 키는 사용자 단위로 스코프되므로 principal 이 필요하다.
 * 키를 선점한 요청만 핸들러로 들어가고, 응답은 래핑 뒤의 최종 바이트(ApiResponse 포장 포함)를 그대로 저장해
 * 재생 응답이 최초 응답과 바이트 단위로 같게 한다.
 *
 * <p>5xx 나 예외로 끝난 요청은 키를 풀어 재전송이 다시 실행되게 한다. 4xx 는 저장한다 —
 * 같은 요청은 같은 검증 실패를 받아야 하고, 그래야 클라이언트가 재시도로 뚫으려 들지 않는다.
 * 응답이 저장 상한을 넘으면 상태 코드만 남기고, 재전송에는 같은 상태 코드와 "다시 조회하라"는 봉투를 보낸다.
 *
 * <p>JSON 본문과 빈 본문만 다룬다. 그 밖의 본문(multipart, 폼)은 헤더가 있어도 손대지 않고 통과시킨다.
 */
@Component
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "Idempotency-Key";
    public static final String REPLAYED_HEADER_NAME = "Idempotent-Replayed";
    public static final String BODY_OMITTED_HEADER_NAME = "Idempotent-Body-Omitted";
    public static final String BODY_OMITTED_CODE = "IDEMPOTENT_RESPONSE_OMITTED";
    /** 이 요청이 키를 선점해 핸들러로 들어갔다는 표시. {@link IdempotencyKeyRequiredInterceptor} 가 확인한다. */
    static final String RESERVED_ATTRIBUTE = IdempotencyFilter.class.getName() + ".RESERVED";
    private static final String BODY_OMITTED_MESSAGE =
            "The original request was processed but its response was too large to keep; fetch the resource again";

    private static final Set<String> MUTATING_METHODS = Set.of(
            HttpMethod.POST.name(), HttpMethod.PUT.name(), HttpMethod.PATCH.name(), HttpMethod.DELETE.name());
    private static final Pattern KEY_PATTERN = Pattern.compile("[A-Za-z0-9._:-]+");

    private final IdempotencyReservationService reservationService;
    private final IdempotencyProperties properties;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled()
                || !MUTATING_METHODS.contains(request.getMethod())
                || request.getHeader(HEADER_NAME) == null
                || !hasFingerprintableBody(request);
    }

    /**
     * JSON 본문이나 빈 본문만 직접 읽어 지문을 만든다. multipart 는 스트림을 먼저 읽으면 컨테이너가 파트를 못 만들고
     * 업로드 전체가 힙에 남는다. PUT·PATCH·DELETE 폼 본문은 시큐리티 체인보다 앞선 FormContentFilter 가 이미
     * 소진해 지문이 본문을 놓친다. 그래서 허용 목록 밖의 본문은 읽지도 감싸지도 않고 그대로 통과시킨다.
     */
    private static boolean hasFingerprintableBody(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null) {
            return request.getContentLengthLong() <= 0;
        }
        try {
            MediaType mediaType = MediaType.parseMediaType(contentType);
            return MediaType.APPLICATION_JSON.isCompatibleWith(mediaType)
                    || mediaType.getSubtype().endsWith("+json");
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Long userId = currentUserId();
        if (userId == null) {
            // 미인증 요청은 뒤의 인가 단계가 401 로 끝낸다. 키를 선점해 둘 이유가 없다.
            filterChain.doFilter(request, response);
            return;
        }
        String key = validKey(request.getHeader(HEADER_NAME));
        byte[] body = request.getInputStream().readAllBytes();
        String fingerprint = RequestFingerprint.of(request.getMethod(), request.getRequestURI(),
                request.getQueryString(), body);

        IdempotencyReservation reservation = reservationService.reserve(userId, key, fingerprint, Instant.now());
        switch (reservation) {
            case Replay replay -> writeReplay(response, replay);
            case ReplayWithoutBody omitted -> writeReplayWithoutBody(response, omitted);
            case InProgress ignored -> throw new BusinessException(IdempotencyErrorType.IDEMPOTENT_REQUEST_IN_PROGRESS);
            case Mismatch ignored -> throw new BusinessException(IdempotencyErrorType.IDEMPOTENCY_KEY_REUSED);
            case Acquired acquired -> executeAndRecord(acquired.id(), new CachedBodyRequestWrapper(request, body),
                    response, filterChain);
        }
    }

    private void executeAndRecord(Long reservationId, HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        ContentCachingResponseWrapper captured = new ContentCachingResponseWrapper(response);
        request.setAttribute(RESERVED_ATTRIBUTE, Boolean.TRUE);
        boolean chainCompleted = false;
        try {
            filterChain.doFilter(request, captured);
            chainCompleted = true;
        } finally {
            if (chainCompleted && captured.getStatus() < 500) {
                reservationService.complete(reservationId, captured.getStatus(), captured.getContentType(),
                        captured.getContentAsByteArray());
            } else {
                reservationService.release(reservationId);
            }
            captured.copyBodyToResponse();
        }
    }

    private static void writeReplay(HttpServletResponse response, Replay replay) throws IOException {
        response.setStatus(replay.status());
        response.setHeader(REPLAYED_HEADER_NAME, "true");
        response.setContentType(replay.contentType() == null
                ? MediaType.APPLICATION_JSON_VALUE : replay.contentType());
        byte[] bytes = replay.body() == null ? new byte[0] : replay.body().getBytes(StandardCharsets.UTF_8);
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
        response.flushBuffer();
    }

    private static void writeReplayWithoutBody(HttpServletResponse response, ReplayWithoutBody omitted)
            throws IOException {
        response.setHeader(BODY_OMITTED_HEADER_NAME, "true");
        boolean success = omitted.status() < 400;
        String envelope = "{\"success\":" + success + ",\"code\":\"" + BODY_OMITTED_CODE
                + "\",\"message\":\"" + BODY_OMITTED_MESSAGE + "\",\"data\":null}";
        writeReplay(response, new Replay(omitted.status(), MediaType.APPLICATION_JSON_VALUE, envelope));
    }

    private String validKey(String header) {
        String key = header.trim();
        if (key.isEmpty() || key.length() > properties.keyMaxLength() || !KEY_PATTERN.matcher(key).matches()) {
            throw new BusinessException(IdempotencyErrorType.IDEMPOTENCY_KEY_INVALID);
        }
        return key;
    }

    private static Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return user.userId();
    }
}
