package com.limbing.limbing.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

@DisplayName("Redis 접속 설정")
class RedisConfigTest {

    private final RedisConfig redisConfig = new RedisConfig();

    @Test
    @DisplayName("비밀번호가 주어지면 접속 설정에 비밀번호가 들어간다")
    void shouldUsePassword_whenPasswordIsGiven() {
        // given
        String password = "s3cr3t-pass";

        // when
        RedisConnectionFactory factory = redisConfig.redisConnectionFactory("redis.example", 6379, false, password);

        // then
        LettuceConnectionFactory lettuce = (LettuceConnectionFactory) factory;
        assertThat(lettuce.getStandaloneConfiguration().getPassword().get()).isEqualTo(password.toCharArray());
        assertThat(lettuce.getStandaloneConfiguration().getHostName()).isEqualTo("redis.example");
        assertThat(lettuce.getStandaloneConfiguration().getPort()).isEqualTo(6379);
    }

    @Test
    @DisplayName("비밀번호가 비어 있으면 인증 없이 접속하도록 설정된다")
    void shouldNotUsePassword_whenPasswordIsBlank() {
        // when
        RedisConnectionFactory empty = redisConfig.redisConnectionFactory("redis.example", 6379, false, "");
        RedisConnectionFactory blank = redisConfig.redisConnectionFactory("redis.example", 6379, false, "   ");

        // then
        assertThat(((LettuceConnectionFactory) empty).getStandaloneConfiguration().getPassword().isPresent()).isFalse();
        assertThat(((LettuceConnectionFactory) blank).getStandaloneConfiguration().getPassword().isPresent()).isFalse();
    }

    @Test
    @DisplayName("SSL 을 켜면 TLS 로 접속하도록 설정된다")
    void shouldUseSsl_whenSslEnabled() {
        // when
        RedisConnectionFactory factory = redisConfig.redisConnectionFactory("redis.example", 6379, true, "");

        // then
        assertThat(((LettuceConnectionFactory) factory).getClientConfiguration().isUseSsl()).isTrue();
    }
}
