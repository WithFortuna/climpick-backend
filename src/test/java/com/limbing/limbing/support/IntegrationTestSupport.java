package com.limbing.limbing.support;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * 스프링 컨텍스트와 Testcontainers 를 쓰는 통합 테스트의 공통 베이스.
 *
 * <p>{@code @Tag("integration")} 은 JUnit5 가 하위 클래스로 상속시킨다. 이 클래스를 상속하는 것만으로
 * {@code integrationTest} 태스크로 분류되고, 상속하지 않은 테스트는 컨테이너 없이 {@code test} 로 돈다.
 * 태그를 각 테스트에 직접 달지 않는 이유다 — 경계가 이 클래스 하나에만 있어야 어긋나지 않는다.
 */
@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTestSupport extends InfraContainerSupport {


}
