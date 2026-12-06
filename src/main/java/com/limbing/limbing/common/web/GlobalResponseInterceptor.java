package com.limbing.limbing.common.web;

import java.util.List;

import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@RestControllerAdvice
class GlobalResponseInterceptor implements ResponseBodyAdvice<Object> {
    private static final List<String> SWAGGER_PATH_PREFIXES = List.of(
            "/springwolf",
            "/swagger-ui",
            "/swagger-ui.html",
            "/v3/api-docs",
            "/swagger-resources",
            "/webjars/swagger-ui"
    );
    private static final List<String> SWAGGER_PACKAGE_PREFIXES = List.of(
            "org.springdoc",
            "io.github.springwolf",
            "springfox.documentation",
            "io.swagger",
            "io.swagger.v3"
    );
    // actuator 엔드포인트(health, prometheus 등)는 자체 응답 포맷을 사용하므로 ApiResponse 래핑에서 제외한다.
    private static final List<String> ACTUATOR_PATH_PREFIXES = List.of("/actuator");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request,
            ServerHttpResponse response
    ) {
        if (body instanceof ApiResponse<?> || isActuatorRequest(request)
                || isSwaggerRequest(request) || isSwaggerType(returnType) || isSwaggerBody(body)) {
            return body;
        }

        ApiResponse<Object> apiResponse = ApiResponse.success(body);
        if (StringHttpMessageConverter.class.isAssignableFrom(selectedConverterType)) {
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            try {
                return objectMapper.writeValueAsString(apiResponse);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Failed to write API response", e);
            }
        }
        return apiResponse;
    }

    private boolean isActuatorRequest(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        return ACTUATOR_PATH_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private boolean isSwaggerRequest(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        return SWAGGER_PATH_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private boolean isSwaggerType(MethodParameter returnType) {
        return hasSwaggerPackage(returnType.getContainingClass().getName())
                || hasSwaggerPackage(returnType.getParameterType().getName())
                || hasSwaggerPackage(returnType.getGenericParameterType().getTypeName());
    }

    private boolean isSwaggerBody(Object body) {
        return body != null && hasSwaggerPackage(body.getClass().getName());
    }

    private boolean hasSwaggerPackage(String typeName) {
        return SWAGGER_PACKAGE_PREFIXES.stream().anyMatch(typeName::startsWith);
    }
}
