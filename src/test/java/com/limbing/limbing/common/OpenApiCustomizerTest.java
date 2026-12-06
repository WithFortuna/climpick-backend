package com.limbing.limbing.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

import com.limbing.limbing.support.IntegrationTestSupport;

/**
 * 실제 문서 대신 직접 만든 OpenAPI 에 커스터마이저를 적용한다.
 * springdoc 이 결과를 캐시해 두 번 실행되지 않으므로, 캐시를 우회해야 멱등성을 검증할 수 있다.
 */
@DisplayName("OpenAPI 커스터마이저")
class OpenApiCustomizerTest extends IntegrationTestSupport {

    private static final String ERROR_SCHEMA_REF = "#/components/schemas/ApiErrorResponse";

    @Autowired
    @Qualifier("errorResponseCustomizer")
    private OpenApiCustomizer errorResponseCustomizer;

    @Autowired
    @Qualifier("successResponseCustomizer")
    private OpenApiCustomizer successResponseCustomizer;

    @Test
    @DisplayName("예시를 선언하지 않은 에러 응답은 공통 에러 스키마로 대체된다")
    void shouldFallBackToErrorSchema_whenErrorResponseDeclaresNoExample() {
        OpenAPI openApi = openApiWith("404", new ApiResponse().description("찾을 수 없음"));

        errorResponseCustomizer.customise(openApi);

        MediaType mediaType = mediaTypeOf(openApi, "404");
        assertThat(mediaType.getSchema().get$ref()).isEqualTo(ERROR_SCHEMA_REF);
        assertThat(openApi.getComponents().getSchemas()).containsKey("ApiErrorResponse");
    }

    @Test
    @DisplayName("두 번 적용해도 성공 응답이 이중으로 감싸지지 않는다")
    void shouldNotWrapTwice_whenSuccessCustomizerAppliedRepeatedly() {
        OpenAPI openApi = openApiWith("200", new ApiResponse()
                .content(new Content().addMediaType("*/*", new MediaType().schema(new StringSchema()))));

        successResponseCustomizer.customise(openApi);
        successResponseCustomizer.customise(openApi);

        Schema<?> data = (Schema<?>) mediaTypeOf(openApi, "200").getSchema().getProperties().get("data");
        assertThat(data.getType())
                .as("data 안에 봉투가 또 들어가면 안 된다")
                .isEqualTo("string");
    }

    private OpenAPI openApiWith(String statusCode, ApiResponse apiResponse) {
        return new OpenAPI()
                .components(new Components())
                .paths(new Paths().addPathItem("/probe", new PathItem()
                        .get(new Operation().responses(new ApiResponses()
                                .addApiResponse(statusCode, apiResponse)))));
    }

    private MediaType mediaTypeOf(OpenAPI openApi, String statusCode) {
        Content content = openApi.getPaths().get("/probe").getGet()
                .getResponses().get(statusCode).getContent();
        return content.values().iterator().next();
    }
}
