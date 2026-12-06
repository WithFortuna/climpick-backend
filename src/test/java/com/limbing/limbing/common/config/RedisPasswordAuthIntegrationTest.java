package com.limbing.limbing.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 비밀번호(requirepass)를 켠 실제 Redis 에 RedisConfig 가 만든 커넥션으로 붙는다.
 * 운영 Redis 에 인증을 켜기 전에, 앱이 REDIS_PASSWORD 로 AUTH 하는지와 없을 때 거부되는지를 고정한다.
 */
@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("Redis 비밀번호 인증 접속")
class RedisPasswordAuthIntegrationTest {

    private static final String PASSWORD = "it-redis-pass";

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.2-alpine"))
            .withCommand("redis-server", "--requirepass", PASSWORD)
            .withExposedPorts(6379);

    // 아직 requirepass 를 켜지 않은 Redis. 반영 순서(secret 에 비밀번호 먼저 → 배포 → Redis 에 requirepass)의 근거다
    @Container
    private static final GenericContainer<?> REDIS_WITHOUT_PASSWORD = new GenericContainer<>(DockerImageName.parse("redis:7.2-alpine"))
            .withExposedPorts(6379);

    private final RedisConfig redisConfig = new RedisConfig();
    private LettuceConnectionFactory factory;

    @AfterEach
    void tearDown() {
        if (factory != null) {
            factory.destroy();
        }
    }

    private RedisConnection connect(String password) {
        return connect(REDIS, password);
    }

    private RedisConnection connect(GenericContainer<?> redis, String password) {
        factory = (LettuceConnectionFactory) redisConfig.redisConnectionFactory(
                redis.getHost(), redis.getMappedPort(6379), false, password);
        factory.afterPropertiesSet();
        factory.start();
        return factory.getConnection();
    }

    @Test
    @DisplayName("비밀번호를 주면 인증을 통과해 명령이 실행된다")
    void shouldExecuteCommands_whenPasswordMatches() {
        // given
        RedisConnection connection = connect(PASSWORD);

        // when
        String pong = connection.ping();

        // then
        assertThat(pong).isEqualTo("PONG");
    }

    @Test
    @DisplayName("비밀번호 없이 접속하면 연결 단계에서 거부된다")
    void shouldRejectConnection_whenPasswordIsMissing() {
        // when & then — Lettuce 는 연결 직후 HELLO 를 보내는데, 인증 전이라 Redis 가 NOAUTH 로 거부한다
        assertThatThrownBy(() -> connect("").ping())
                .isInstanceOf(RedisConnectionFailureException.class)
                .hasStackTraceContaining("NOAUTH");
    }

    @Test
    @DisplayName("Redis 에 아직 비밀번호가 없어도 비밀번호를 보내는 앱은 접속된다")
    void shouldConnect_whenAppSendsPasswordButRedisHasNone() {
        // given — 앱 secret 에 REDIS_PASSWORD 를 먼저 넣고 배포한 상태, Redis 는 아직 requirepass 없음
        RedisConnection connection = connect(REDIS_WITHOUT_PASSWORD, PASSWORD);

        // when
        String pong = connection.ping();

        // then
        assertThat(pong).isEqualTo("PONG");
    }
}
