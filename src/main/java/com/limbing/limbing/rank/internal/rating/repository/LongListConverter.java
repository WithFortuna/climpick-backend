package com.limbing.limbing.rank.internal.rating.repository;

import java.util.List;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * [INTERNAL] {@code List<Long>} ↔ JSON 배열 컬럼. 빈 목록은 NULL 로 저장하고 NULL 은 빈 목록으로 읽는다.
 *
 * <p>user·gym 모듈에도 같은 컨버터가 있지만 {@code internal} 이라 가져다 쓸 수 없다.
 * 네이티브 UPDATE 로 쓰는 경로도 같은 직렬화를 타도록 {@link #toJson(List)} 를 정적으로 열어 둔다.
 */
@Converter
public class LongListConverter implements AttributeConverter<List<Long>, String> {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final TypeReference<List<Long>> TYPE_REF = new TypeReference<>() {};

    public static String toJson(List<Long> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return MAPPER.writeValueAsString(values);
    }

    @Override
    public String convertToDatabaseColumn(List<Long> attribute) {
        return toJson(attribute);
    }

    @Override
    public List<Long> convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return List.of();
        }
        return MAPPER.readValue(dbData, TYPE_REF);
    }
}
