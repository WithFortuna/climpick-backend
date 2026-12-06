package com.limbing.limbing.common.config;

import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.binder.MeterBinder;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.HibernateMetrics;
import org.hibernate.stat.HibernateQueryMetrics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Hibernate 통계를 Micrometer 메트릭으로 노출한다. (전제조건: hibernate.generate_statistics=true)
 *
 * <p>Spring Boot 3.0 에서 Hibernate 메트릭 auto-configuration 이 제거되어 바인더를 직접 등록해야 한다.
 * MeterBinder 빈은 Spring Boot 가 모든 레지스트리(Prometheus 포함)에 자동 바인딩하므로
 * 레지스트리 초기화 순서 문제를 피할 수 있다.
 */
@Configuration
class HibernateMetricsConfig {

    private static final String SESSION_FACTORY_NAME = "limbing";

    // per-query 메트릭: hibernate.query.execution.max.time 등 (슬로우 쿼리 모니터링용)
    @Bean
    MeterBinder hibernateQueryMetrics(EntityManagerFactory emf) {
        SessionFactory sessionFactory = emf.unwrap(SessionFactory.class);
        return new HibernateQueryMetrics(sessionFactory, SESSION_FACTORY_NAME, Tags.empty());
    }

    // 세션 레벨 메트릭: hibernate.sessions.*, hibernate.cache.*, hibernate.statements 등 (저카디널리티)
    @Bean
    MeterBinder hibernateMetrics(EntityManagerFactory emf) {
        SessionFactory sessionFactory = emf.unwrap(SessionFactory.class);
        return new HibernateMetrics(sessionFactory, SESSION_FACTORY_NAME, Tags.empty());
    }
}
