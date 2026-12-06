package com.limbing.limbing.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.limbing.limbing.common.exception.ErrorType;
import com.limbing.limbing.support.IntegrationTestSupport;

@DisplayName("OpenAPI 응답 문서화")
class OpenApiResponseDocsTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    private static JsonNode apiDocs;

    @BeforeAll
    static void resetCache() {
        apiDocs = null;
    }

    private JsonNode apiDocs() throws Exception {
        if (apiDocs == null) {
            String body = mockMvc.perform(get("/v3/api-docs").with(user("admin").roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            apiDocs = new ObjectMapper().readTree(body);
        }
        return apiDocs;
    }

    @Test
    @DisplayName("에러 스키마가 components 에 등록되어 $ref 가 끊기지 않는다")
    void shouldRegisterErrorSchema_whenApiDocsGenerated() throws Exception {
        JsonNode schemas = apiDocs().path("components").path("schemas");

        assertThat(schemas.has("ApiErrorResponse"))
                .as("ApiErrorResponse 가 없으면 $ref 가 끊겨 Swagger UI 가 \"string\" 으로 폴백한다")
                .isTrue();
    }

    @Test
    @DisplayName("예시를 선언한 에러 응답은 실제 에러 코드를 그대로 노출한다")
    void shouldKeepDeclaredExample_whenErrorResponseDeclaresOne() throws Exception {
        JsonNode socialLogin = apiDocs()
                .path("paths").path("/api/v1/auth/social-login").path("post")
                .path("responses");

        JsonNode unsupportedProvider = jsonMediaType(socialLogin.path("400"));
        assertThat(hasDeclaredExample(unsupportedProvider)).isTrue();
        assertThat(declaredExamples(unsupportedProvider)).contains("USER_UNSUPPORTED_PROVIDER");

        // nonce 실패와 ID 토큰 실패는 같은 401 이지만 실제 응답 본문이 다르므로 예시가 둘 다 있어야 한다.
        String unauthorized = declaredExamples(jsonMediaType(socialLogin.path("401")));
        assertThat(unauthorized).contains("USER_INVALID_NONCE");
        assertThat(unauthorized).contains("UNAUTHORIZED");
    }

    @Test
    @DisplayName("소셜 로그인 요청 본문은 지원하는 provider 마다 예시를 노출한다")
    void shouldDeclareRequestExamplePerProvider_whenSocialLoginDocumented() throws Exception {
        JsonNode requestBody = apiDocs()
                .path("paths").path("/api/v1/auth/social-login").path("post")
                .path("requestBody");

        List<String> providers = new ArrayList<>();
        jsonMediaType(requestBody).path("examples")
                .forEach(example -> providers.add(example.path("value").path("provider").asText()));
        assertThat(providers).contains("GOOGLE", "APPLE", "KAKAO", "NAVER", "FAKE_PROVIDER");
    }

    @Test
    @DisplayName("회원 탈퇴 요청 본문은 자격 증명이 필요한 provider 마다 예시를 노출한다")
    void shouldDeclareRequestExamplePerProvider_whenWithdrawDocumented() throws Exception {
        JsonNode requestBody = apiDocs()
                .path("paths").path("/api/v1/users/me").path("delete")
                .path("requestBody");

        assertThat(requestBody.path("required").asBoolean(false))
                .as("KAKAO/GOOGLE/일반 계정은 본문을 생략할 수 있다")
                .isFalse();
        String examples = declaredExamples(jsonMediaType(requestBody));
        assertThat(examples)
                .contains("authorizationCode")
                .contains("accessToken");
        assertThat(jsonMediaType(requestBody).path("examples").fieldNames())
                .toIterable()
                .anyMatch(name -> name.contains("APPLE"))
                .anyMatch(name -> name.contains("NAVER"))
                .anyMatch(name -> name.contains("KAKAO"));
    }

    @Test
    @DisplayName("분기 응답 로그인·가입은 v2 로 문서화되고 v1 같은 경로는 deprecated 로 표시된다")
    void shouldDocumentV2AuthAndDeprecateV1_whenAuthVersionSplit() throws Exception {
        JsonNode paths = apiDocs().path("paths");

        for (String op : List.of("social-login", "login", "signup")) {
            JsonNode v2 = paths.path("/api/v2/auth/" + op).path("post");
            JsonNode v1 = paths.path("/api/v1/auth/" + op).path("post");
            assertThat(v2.isMissingNode()).as("v2 %s 문서", op).isFalse();
            assertThat(v2.path("deprecated").asBoolean(false)).as("v2 %s deprecated 아님", op).isFalse();
            assertThat(v1.path("deprecated").asBoolean(false)).as("v1 %s deprecated", op).isTrue();
            assertThat(v1.path("operationId").asText()).isNotEqualTo(v2.path("operationId").asText());
        }
    }

    @Test
    @DisplayName("탈퇴 생애주기 API 는 경로를 바꾸지 않은 채 Withdrawn 태그로 묶인다")
    void shouldKeepPathsUnderWithdrawnTag_whenWithdrawnApisConsolidated() throws Exception {
        JsonNode paths = apiDocs().path("paths");

        assertThat(paths.path("/api/v2/users/me").path("delete").path("tags").toString()).contains("Withdrawn");
        for (String path : List.of("/api/v1/auth/withdrawn/recover", "/api/v1/auth/withdrawn/restart",
                "/api/v1/auth/suspended/withdraw")) {
            assertThat(paths.path(path).path("post").path("tags").toString()).as(path).contains("Withdrawn");
        }
    }

    @Test
    @DisplayName("성공 응답은 실제로 감싸지는 ApiResponse 봉투로 문서화된다")
    void shouldWrapWithEnvelope_whenSuccessResponseHasBody() throws Exception {
        JsonNode schema = apiDocs()
                .path("paths").path("/api/v1/auth/social-login").path("post")
                .path("responses").path("200")
                .path("content").path("*/*").path("schema");

        assertThat(schema.path("properties").fieldNames())
                .toIterable()
                .containsExactlyInAnyOrder("success", "code", "message", "data");
        // 원래 DTO 스키마는 data 안에 보존되어야 중첩 예시(토큰 등)가 계속 렌더링된다.
        assertThat(schema.path("properties").path("data").path("$ref").asText())
                .isEqualTo("#/components/schemas/AuthResponse");
    }

    @Test
    @DisplayName("본문이 없는 204 응답은 봉투를 씌우지 않는다")
    void shouldNotWrap_whenSuccessResponseHasNoBody() throws Exception {
        JsonNode response = apiDocs()
                .path("paths").path("/api/v1/records/{recordId}").path("delete")
                .path("responses").path("204");

        assertThat(response.isMissingNode()).isFalse();
        assertThat(response.path("content").isMissingNode())
                .as("void 핸들러는 인터셉터를 타지 않아 실제로도 본문이 없다")
                .isTrue();
    }

    private JsonNode jsonMediaType(JsonNode response) {
        return response.path("content").path("application/json");
    }

    /** 이름 없는 단일 예시는 example, 이름 붙은 다중 예시는 examples 로 직렬화된다. */
    private boolean hasDeclaredExample(JsonNode mediaType) {
        return !mediaType.path("example").isMissingNode() || !mediaType.path("examples").isMissingNode();
    }

    private String declaredExamples(JsonNode mediaType) {
        return mediaType.path("example").toString() + mediaType.path("examples").toString();
    }

    @Test
    @DisplayName("모든 에러 응답이 실존하는 ErrorType 의 실제 코드를 예시로 노출한다")
    void shouldDocumentRealErrorCode_forEveryErrorResponse() throws Exception {
        Map<String, Set<Integer>> registry = errorTypeRegistry();
        List<String> noExample = new ArrayList<>();
        List<String> unknownCode = new ArrayList<>();
        List<String> statusMismatch = new ArrayList<>();

        forEachErrorResponse((endpoint, status, mediaType) -> {
            if (!hasDeclaredExample(mediaType)) {
                noExample.add(endpoint + " " + status);
                return;
            }
            for (String code : declaredCodes(mediaType)) {
                Set<Integer> statuses = registry.get(code);
                if (statuses == null) {
                    unknownCode.add("%s %s -> %s".formatted(endpoint, status, code));
                } else if (!statuses.contains(Integer.parseInt(status))) {
                    statusMismatch.add("%s %s -> %s 는 %s 에만 쓰인다"
                            .formatted(endpoint, status, code, statuses));
                }
            }
        });

        assertThat(noExample).as("실제 에러 코드 예시가 없어 자리표시자로 노출되는 응답").isEmpty();
        assertThat(unknownCode).as("어떤 ErrorType 에도 없는 코드").isEmpty();
        assertThat(statusMismatch).as("코드의 실제 HttpStatus 와 선언된 상태코드가 다름").isEmpty();
    }

    /** 문서에 쓰인 코드가 실존하는지 검증하기 위해 ErrorType 구현 enum 을 스캔해 code -> status 로 모은다. */
    private Map<String, Set<Integer>> errorTypeRegistry() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false) {
                    @Override
                    protected boolean isCandidateComponent(AnnotatedBeanDefinition beanDefinition) {
                        return true;
                    }
                };
        scanner.addIncludeFilter(new AssignableTypeFilter(ErrorType.class));

        Map<String, Set<Integer>> registry = new HashMap<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("com.limbing.limbing")) {
            Class<?> type = Class.forName(definition.getBeanClassName());
            if (!type.isEnum()) {
                continue;
            }
            for (Object constant : type.getEnumConstants()) {
                ErrorType errorType = (ErrorType) constant;
                registry.computeIfAbsent(errorType.code(), key -> new HashSet<>())
                        .add(errorType.status().value());
            }
        }
        assertThat(registry).as("ErrorType enum 스캔 실패 시 이 테스트는 아무것도 검증하지 못한다").isNotEmpty();
        return registry;
    }

    private List<String> declaredCodes(JsonNode mediaType) {
        List<String> codes = new ArrayList<>();
        JsonNode single = mediaType.path("example").path("code");
        if (!single.isMissingNode()) {
            codes.add(single.asText());
        }
        mediaType.path("examples").forEach(example -> {
            JsonNode code = example.path("value").path("code");
            if (!code.isMissingNode()) {
                codes.add(code.asText());
            }
        });
        return codes;
    }

    private void forEachErrorResponse(ErrorResponseVisitor visitor) throws Exception {
        JsonNode paths = apiDocs().path("paths");
        for (Iterator<String> pathNames = paths.fieldNames(); pathNames.hasNext(); ) {
            String path = pathNames.next();
            JsonNode operations = paths.path(path);
            for (Iterator<String> methods = operations.fieldNames(); methods.hasNext(); ) {
                String method = methods.next();
                JsonNode responses = operations.path(method).path("responses");
                for (Iterator<String> statuses = responses.fieldNames(); statuses.hasNext(); ) {
                    String status = statuses.next();
                    if (isErrorStatus(status)) {
                        visitor.visit(method + " " + path, status, jsonMediaType(responses.path(status)));
                    }
                }
            }
        }
    }

    @FunctionalInterface
    private interface ErrorResponseVisitor {
        void visit(String endpoint, String status, JsonNode mediaType);
    }

    private boolean isErrorStatus(String status) {
        try {
            return Integer.parseInt(status) >= 400;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
