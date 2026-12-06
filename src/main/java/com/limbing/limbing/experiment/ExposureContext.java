package com.limbing.limbing.experiment;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * 노출 1건을 만든 사건. experiment 는 사건의 의미를 모르므로 호출자가 채운다.
 *
 * @param dedupKey   사건의 발생 키. 같은 사건의 재전달이면 같은 값이어야 한다. 실험 키는 experiment 가 앞에 붙인다
 * @param occurredAt 사건 시각. 노출 기록 시각이 아니다
 * @param attributes 분석에 쓸 사건 속성. 그대로 JSON 으로 저장되고 분석 이벤트 속성으로 나간다
 */
public record ExposureContext(String dedupKey, Instant occurredAt, Map<String, Object> attributes) {

    public ExposureContext {
        Objects.requireNonNull(dedupKey, "dedupKey");
        Objects.requireNonNull(occurredAt, "occurredAt");
        attributes = Map.copyOf(attributes);
    }
}
