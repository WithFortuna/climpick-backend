package com.limbing.limbing.common;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.springdoc.core.annotations.ParameterObject;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.groups.Default;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
class OpenApiConfig {
    private static final String BEARER_AUTH = "bearerAuth";
    private static final String ERROR_SCHEMA_NAME = "ApiErrorResponse";
    private static final String ERROR_SCHEMA_REF = "#/components/schemas/" + ERROR_SCHEMA_NAME;
    private static final String JSON_MEDIA_TYPE = "application/json";
    private static final Set<String> ENVELOPE_PROPERTIES = Set.of("success", "code", "message", "data");

    @Bean
    OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("ClimPick API")
                        .version("v1")
                        .description("ClimPick backend API specification"))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }

    /**
     * springdoc 은 {@code @NotNull} 의 {@code groups} 를 무시하고 무조건 required 로 그린다. 같은
     * {@code @ParameterObject} DTO 를 여러 엔드포인트가 공유하며 검증 그룹으로 필수 여부를 달리하는 경우
     * ({@code @Valid} 는 Default 그룹, {@code @Validated(groups)} 는 지정 그룹), 실제 검증과 같은 규칙으로
     * required 를 다시 계산한다.
     */
    @Bean
    OperationCustomizer validationGroupAwareRequiredCustomizer() {
        return (operation, handlerMethod) -> {
            if (operation.getParameters() == null) {
                return operation;
            }
            for (MethodParameter methodParameter : handlerMethod.getMethodParameters()) {
                if (!methodParameter.hasParameterAnnotation(ParameterObject.class)) {
                    continue;
                }
                Set<Class<?>> activeGroups = activeValidationGroups(methodParameter);
                for (Field field : methodParameter.getParameterType().getDeclaredFields()) {
                    List<Class<?>[]> constraintGroups = groupsOfNotNullConstraints(field);
                    if (constraintGroups.isEmpty()) {
                        continue;
                    }
                    boolean required = constraintGroups.stream()
                            .map(groups -> groups.length == 0 ? new Class<?>[]{Default.class} : groups)
                            .anyMatch(groups -> Arrays.stream(groups).anyMatch(activeGroups::contains));
                    operation.getParameters().stream()
                            .filter(parameter -> field.getName().equals(parameter.getName()))
                            .forEach(parameter -> parameter.setRequired(required));
                }
            }
            return operation;
        };
    }

    private static List<Class<?>[]> groupsOfNotNullConstraints(Field field) {
        List<Class<?>[]> groups = new ArrayList<>();
        NotNull notNull = field.getAnnotation(NotNull.class);
        NotBlank notBlank = field.getAnnotation(NotBlank.class);
        NotEmpty notEmpty = field.getAnnotation(NotEmpty.class);
        if (notNull != null) {
            groups.add(notNull.groups());
        }
        if (notBlank != null) {
            groups.add(notBlank.groups());
        }
        if (notEmpty != null) {
            groups.add(notEmpty.groups());
        }
        return groups;
    }

    /** 핸들러 파라미터의 {@code @Validated(groups)} 가 있으면 그 그룹, 없으면 Bean Validation 기본인 Default 그룹. */
    private static Set<Class<?>> activeValidationGroups(MethodParameter methodParameter) {
        Validated validated = methodParameter.getParameterAnnotation(Validated.class);
        if (validated == null || validated.value().length == 0) {
            return Set.of(Default.class);
        }
        return Set.of(validated.value());
    }

    /**
     * 예시를 직접 선언하지 않은 에러 응답의 본문을 공통 에러 응답({@code ApiResponse} 실패 형태)으로 교체한다.
     * 예시를 선언한 응답은 실제 에러 코드를 담고 있으므로 그대로 둔다.
     */
    @Bean
    OpenApiCustomizer errorResponseCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            registerErrorSchema(openApi);

            openApi.getPaths()
                .forEach((uri, endpointsOfUri) -> endpointsOfUri.readOperations()
                        .forEach(customizeEndpointResponseExample()));
        };
    }

    private @NonNull Consumer<Operation> customizeEndpointResponseExample() {
        return operation -> {
            ApiResponses responses = operation.getResponses();
            if (responses == null) {
                return;
            }
            responses.forEach((statusCode, apiResponse) -> {
                if (isErrorStatus(statusCode) && !hasDeclaredExample(apiResponse)) {
                    apiResponse.setContent(errorContent());
                }
            });
        };
    }

    private void registerErrorSchema(OpenAPI openApi) {
        if (openApi.getComponents() == null) {
            openApi.setComponents(new Components());
        }
        openApi.getComponents().addSchemas(ERROR_SCHEMA_NAME, errorResponseSchema());
    }

    /** 컨트롤러에서 실제 에러 코드를 담은 예시를 직접 선언했는지 판별한다. */
    private boolean hasDeclaredExample(ApiResponse apiResponse) {
        Content content = apiResponse.getContent();
        if (content == null) {
            return false;
        }
        MediaType mediaType = content.get(JSON_MEDIA_TYPE);
        if (mediaType == null) {
            return false;
        }
        return mediaType.getExample() != null
                || (mediaType.getExamples() != null && !mediaType.getExamples().isEmpty());
    }

    /**
     * 성공 응답(2xx)의 본문은 {@code GlobalResponseInterceptor} 가 {@code ApiResponse} 로 감싸므로,
     * 문서에도 같은 봉투를 씌워 실제 응답과 일치시킨다. 원래 스키마는 {@code data} 안으로 들어간다.
     */
    @Bean
    OpenApiCustomizer successResponseCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().values().forEach(pathItem ->
                    pathItem.readOperations().forEach(operation -> {
                        ApiResponses responses = operation.getResponses();
                        if (responses == null) {
                            return;
                        }
                        responses.forEach((statusCode, apiResponse) -> {
                            if (isSuccessStatus(statusCode)) {
                                wrapWithEnvelope(apiResponse);
                            }
                        });
                    }));
        };
    }

    private void wrapWithEnvelope(ApiResponse apiResponse) {
        Content content = apiResponse.getContent();
        if (content == null) {
            // 204 처럼 본문이 없는 응답. void 핸들러는 인터셉터를 타지 않으므로 실제로도 본문이 없다.
            return;
        }
        content.values().forEach(mediaType -> {
            Schema<?> dataSchema = mediaType.getSchema();
            if (dataSchema == null || isEnvelope(dataSchema)) {
                return;
            }
            mediaType.setSchema(successEnvelopeSchema(dataSchema));
        });
    }

    /** 이미 봉투가 씌워진 스키마를 다시 감싸 {@code data.data} 가 되는 것을 막는다. */
    private boolean isEnvelope(Schema<?> schema) {
        Map<String, Schema> properties = schema.getProperties();
        return properties != null && properties.keySet().containsAll(ENVELOPE_PROPERTIES);
    }

    private Schema<?> successEnvelopeSchema(Schema<?> dataSchema) {
        return new ObjectSchema()
                .addProperty("success", new BooleanSchema().example(true))
                .addProperty("code", new StringSchema().example("SUCCESS"))
                .addProperty("message", new StringSchema().example("OK"))
                .addProperty("data", dataSchema);
    }

    private boolean isSuccessStatus(String statusCode) {
        try {
            int code = Integer.parseInt(statusCode);
            return code >= 200 && code < 300;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean isErrorStatus(String statusCode) {
        try {
            return Integer.parseInt(statusCode) >= 400;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private Content errorContent() {
        return new Content().addMediaType(
                JSON_MEDIA_TYPE,
                new MediaType().schema(new Schema<>().$ref(ERROR_SCHEMA_REF)));
    }

    private Schema<?> errorResponseSchema() {
        return new ObjectSchema()
                .addProperty("success", new BooleanSchema().example(false))
                .addProperty("code", new StringSchema().example("ERROR_CODE"))
                .addProperty("message", new StringSchema().example("에러 메시지"))
                .addProperty("data", new ObjectSchema().nullable(true).example(null));
    }
}
