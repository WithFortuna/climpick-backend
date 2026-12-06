/**
 * [INTERNAL] 실험 모듈 — 사용자를 실험군에 배정하고 노출(exposure)을 기록한다.
 *
 * <p>배정은 저장소 없이 결정적 해시로 재현되며, 노출은 자신이 소유한 experiment_exposures 테이블에만 쓴다.
 * 어떤 도메인에도 의존하지 않는다 — 군에 따라 동작이 갈리는 모듈이 분기점에서 {@link
 * com.limbing.limbing.experiment.ExperimentApi#assign} 을 부르고, 노출을 만든 사건의 키·시각·속성을 넘긴다.
 */
@ApplicationModule(allowedDependencies = {})
package com.limbing.limbing.experiment;

import org.springframework.modulith.ApplicationModule;
