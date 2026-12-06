package com.limbing.limbing.common.exception;

import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.util.StringUtils;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import com.limbing.limbing.common.web.ApiResponse;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;

import lombok.extern.slf4j.Slf4j;

// TODO: 예외가 생겼을 때 로그 찍는거도 공통 관심사인데 AOP로 못빼나?
@Slf4j
@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException exception) {
        ErrorType errorType = exception.errorType();
        logByStatus(errorType.status(), "Business exception [" + errorType.code() + "]: " + exception.getMessage(), exception);
        return error(errorType);
    }

    // ------ spring security exception
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiResponse<Void>> handleAuthenticationException(AuthenticationException exception) {
        logByStatus(CommonErrorType.UNAUTHORIZED.status(), "Authentication failed: " + exception.getMessage(), exception);
        return error(CommonErrorType.UNAUTHORIZED);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<Void>> handleAccessDeniedException(AccessDeniedException exception) {
        logByStatus(CommonErrorType.FORBIDDEN.status(), "Access denied: " + exception.getMessage(), exception);
        return error(CommonErrorType.FORBIDDEN);
    }

    // ------ spring web (validation) exception
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValidException(MethodArgumentNotValidException exception) {
        CommonErrorType errorType = CommonErrorType.METHOD_ARGUMENT_NOT_VALID;
        String message = exception.getBindingResult().getAllErrors().stream()
            .map(GlobalExceptionHandler::describeValidationError)
            .filter(StringUtils::hasText)
            .collect(Collectors.joining(", "));
        logByStatus(errorType.status(), "Validation failed: " + message, exception);
        return ResponseEntity
            .status(errorType.status())
            .body(ApiResponse.error(errorType.code(),
                StringUtils.hasText(message) ? message : errorType.message())
            );
    }

    // 어떤 필드의 검증이 실패했는지 클라이언트가 식별할 수 있도록 "field: message" 형태로 응답한다.
    private static String describeValidationError(ObjectError error) {
        String message = error.getDefaultMessage();
        if (!StringUtils.hasText(message)) {
            return null;
        }
        if (error instanceof FieldError fieldError) {
            return fieldError.getField() + ": " + message;
        }
        return message;
    }

    // 필수 요청 파라미터 누락은 클라이언트 입력 오류이므로 400 으로 응답한다.
    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ApiResponse<Void>> handleMissingServletRequestParameter(
            MissingServletRequestParameterException exception) {
        logByStatus(CommonErrorType.BAD_REQUEST.status(),
                "Missing request parameter: " + exception.getParameterName(), exception);
        return ResponseEntity
                .status(CommonErrorType.BAD_REQUEST.status())
                .body(ApiResponse.error(CommonErrorType.BAD_REQUEST.code(),
                        exception.getParameterName() + ": 필수 요청 파라미터입니다"));
    }

    // 요청 파라미터·경로 변수의 형 변환 실패(숫자 자리에 문자 등)는 클라이언트 입력 오류이므로 400 으로 응답한다.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiResponse<Void>> handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity
                .status(CommonErrorType.BAD_REQUEST.status())
                .body(ApiResponse.error(CommonErrorType.BAD_REQUEST.code(),
                        exception.getName() + ": 형식이 올바르지 않은 값입니다"));
    }

    // 요청 본문 역직렬화 실패(enum 등 매핑 불가, 잘못된 JSON)는 클라이언트 입력 오류이므로 400 으로 응답한다.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse<Void>> handleHttpMessageNotReadable(HttpMessageNotReadableException exception) {
        String message = describeNotReadable(exception);
        logByStatus(CommonErrorType.BAD_REQUEST.status(), "Request body not readable: " + message, exception);
        return ResponseEntity
                .status(CommonErrorType.BAD_REQUEST.status())
                .body(ApiResponse.error(CommonErrorType.BAD_REQUEST.code(), message));
    }

    /** enum 매핑 실패는 필드명·허용값을 안내하고, 그 외 파싱 오류는 일반 메시지로 응답한다. */
    private String describeNotReadable(HttpMessageNotReadableException exception) {
        if (exception.getCause() instanceof InvalidFormatException cause && cause.getTargetType().isEnum()) {
            String field = cause.getPath().stream()
                    .map(JacksonException.Reference::getPropertyName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining("."));
            String allowed = Arrays.stream(cause.getTargetType().getEnumConstants())
                    .map(Object::toString)
                    .collect(Collectors.joining(", "));
            return "%s: '%s' 은(는) 허용되지 않는 값입니다. 가능한 값: [%s]"
                    .formatted(StringUtils.hasText(field) ? field : "(unknown)", cause.getValue(), allowed);
        }
        return CommonErrorType.BAD_REQUEST.message();
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiResponse<Void>> handleResponseStatusException(ResponseStatusException exception) {
        HttpStatusCode statusCode = exception.getStatusCode();
        String code = codeOf(statusCode);
        String message = StringUtils.hasText(exception.getReason()) ? exception.getReason() : messageOf(statusCode);
        logByStatus(statusCode, "Response status exception [" + statusCode.value() + "]: " + message, exception);
        return ResponseEntity
                .status(statusCode.value())
                .body(ApiResponse.error(code, message));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleException(Exception exception) {
        log.error("Unhandled exception", exception);
        return error(CommonErrorType.INTERNAL_SERVER_ERROR);
    }

    // 5xx 는 서버 결함이라 항상 스택트레이스와 함께 남긴다.
    // 4xx 는 요청마다 흔해 한 줄만 남기고, 이 로거를 DEBUG 로 내렸을 때만(/actuator/loggers) 스택트레이스를 붙인다.
    private static void logByStatus(HttpStatusCode status, String summary, Exception exception) {
        if (status.is5xxServerError()) {
            log.error(summary, exception);
            return;
        }
        if (log.isDebugEnabled()) {
            log.warn(summary, exception);
            return;
        }
        log.warn(summary);
    }

    private ResponseEntity<ApiResponse<Void>> error(ErrorType errorType) {
        return ResponseEntity
                .status(errorType.status())
                .body(ApiResponse.error(errorType));
    }

    private String codeOf(HttpStatusCode statusCode) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        if (status != null) {
            return status.name();
        }
        return "HTTP_" + statusCode.value();
    }

    private String messageOf(HttpStatusCode statusCode) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        if (status != null) {
            return status.getReasonPhrase();
        }
        return "HTTP " + statusCode.value();
    }
}
