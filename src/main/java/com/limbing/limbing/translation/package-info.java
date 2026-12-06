/**
 * Translation 모듈 — UGC 번역 캐시.
 *
 * <p>원문을 소유한 모듈(record 등)이 (content_type, content_id, target_lang) 로 번역본을 적재·조회한다.
 * 이 모듈은 content_id 가 무엇을 가리키는지 알지 못한다 — 뷰어 언어 해석과 원문 로딩은 호출자 몫이고,
 * 여기는 그저 (타입, id, 언어) → 번역문 저장소다. 그래서 어떤 도메인 모듈에도 의존하지 않으며,
 * 역방향 의존(user → translation 등)이 나중에 생겨도 순환이 발생하지 않는다.
 */
@ApplicationModule(
        allowedDependencies = {"common::exception"}
)
package com.limbing.limbing.translation;

import org.springframework.modulith.ApplicationModule;
