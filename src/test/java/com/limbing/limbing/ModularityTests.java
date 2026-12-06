package com.limbing.limbing;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Spring Modulith 구조 검증 테스트.
 *
 * 이 테스트가 하는 일:
 * 1. verify() — 모듈 간 잘못된 의존(internal 패키지 접근 등)을 탐지
 * 2. Documenter — 모듈 의존 관계를 UML/Asciidoc 문서로 생성
 *
 * 만약 Property 모듈이 User 모듈의 internal 패키지 클래스를 직접 import하면
 * 이 테스트가 실패한다 → 모듈 경계를 컴파일 타임이 아닌 테스트 타임에 강제
 */
class ModularityTests {

    ApplicationModules modules = ApplicationModules.of(LimbingApplication.class);

    @Test
    void verifyModuleStructure() {
        modules.verify();
    }

    @Test
    void printModules() {
        modules.forEach(System.out::println);
    }

    @Test
    void generateDocumentation() {
        new Documenter(modules).writeDocumentation();
    }
}
