package com.limbing.limbing.support;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
public abstract class InfraContainerSupport {
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("limbing_test")
            .withUsername("limbing")
            .withPassword("limbing");

    private static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.2-alpine"))
        .withExposedPorts(6379);

    private static final GenericContainer<?> RABBITMQ = new GenericContainer<>(DockerImageName.parse("rabbitmq:3.13-alpine"))
        .withExposedPorts(5672);

    @DynamicPropertySource
    protected static void registerMySQLProperties(DynamicPropertyRegistry registry) {
        // 운영(config/database.yml)과 같은 배치 의미론으로 돈다 — 켜면 multi-row INSERT 한 문장이라 한 행 오류가 문장 전체를 거부한다.
        registry.add("spring.datasource.url", () -> mysql().getJdbcUrl() + "?rewriteBatchedStatements=true");
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.username", () -> mysql().getUsername());
        registry.add("spring.datasource.password", () -> mysql().getPassword());
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @DynamicPropertySource
    protected static void registerRedisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", () -> redis().getHost());
        registry.add("spring.data.redis.port", () -> redis().getMappedPort(6379));
        registry.add("spring.data.redis.ssl.enabled", () -> false);
    }

    @DynamicPropertySource
    protected static void registerRabbitMqProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.rabbitmq.host", () -> rabbitMq().getHost());
        registry.add("spring.rabbitmq.port", () -> rabbitMq().getMappedPort(5672));
    }

    protected static synchronized MySQLContainer<?> mysql() {
        if (!MYSQL.isRunning()) {
            MYSQL.start();
        }
        return MYSQL;
    }

    protected static synchronized GenericContainer<?> redis() {
        if (!REDIS.isRunning()) {
            REDIS.start();
        }
        return REDIS;
    }

    protected static synchronized GenericContainer<?> rabbitMq() {
        if (!RABBITMQ.isRunning()) {
            RABBITMQ.start();
        }
        return RABBITMQ;
    }

    /**
     * 원시 JDBC 로 시각 컬럼을 심을 때 쓴다.
     *
     * <p>Hibernate 는 {@code Instant} 를 UTC 벽시계로 쓰고 이 MySQL 컨테이너도 UTC 로 돈다. 반면
     * Connector/J 에 {@code Instant}·{@code Timestamp.from(...)} 을 그대로 넘기면 JVM 로컬 벽시계가
     * 변환 없이 실려, 애플리케이션이 쓴 값과 다른 시점으로 저장된다. 픽스처가 실제 데이터와 같은
     * 시점을 가리키도록 UTC 벽시계로 변환해 바인딩한다.
     */
    protected static Timestamp utcTimestamp(Instant instant) {
        return Timestamp.valueOf(LocalDateTime.ofInstant(instant, ZoneOffset.UTC));
    }
}
