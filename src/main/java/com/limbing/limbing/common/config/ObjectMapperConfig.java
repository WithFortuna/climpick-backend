package com.limbing.limbing.common.config;

import org.openapitools.jackson.nullable.JsonNullableJackson3Module;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class ObjectMapperConfig {
	@Bean
	public ObjectMapper redisObjectMapper() {
		return JsonMapper.builder()
			.disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
			.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.build();
	}

	/** Boot 가 JacksonModule 빈을 MVC 의 JsonMapper 에 등록한다. jar 의 ServiceLoader 탐색에 기대지 않는다. */
	@Bean
	public JsonNullableJackson3Module jsonNullableModule() {
		return new JsonNullableJackson3Module();
	}
}
