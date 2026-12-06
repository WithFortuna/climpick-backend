package com.limbing.limbing.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.util.StringUtils;

@Configuration
public class RedisConfig {

	@Bean
	RedisConnectionFactory redisConnectionFactory(
		@Value("${spring.data.redis.host}") String host,
		@Value("${spring.data.redis.port}") int port,
		@Value("${spring.data.redis.ssl.enabled}") boolean sslEnabled,
		@Value("${spring.data.redis.password:}") String password
	) {
		RedisStandaloneConfiguration redisConfig = new RedisStandaloneConfiguration(host, port);
		// 비밀번호가 없으면 AUTH 를 보내지 않는다(인증 없는 Redis 와 그대로 동작).
		if (StringUtils.hasText(password)) {
			redisConfig.setPassword(RedisPassword.of(password));
		}
		LettuceClientConfiguration.LettuceClientConfigurationBuilder clientConfigBuilder = LettuceClientConfiguration.builder();

		if(sslEnabled) {
			// TLS는 활성화. 대신 인증서 검증은 건너뛴다.
			clientConfigBuilder.useSsl().disablePeerVerification();
		}

		return new LettuceConnectionFactory(redisConfig, clientConfigBuilder.build());
	}
}
