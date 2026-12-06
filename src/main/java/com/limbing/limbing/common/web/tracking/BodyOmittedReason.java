package com.limbing.limbing.common.web.tracking;

public enum BodyOmittedReason {
    /** JSON 이 아닌 본문(multipart, form 등)은 래핑하지 않는다 */
    NOT_JSON,
    /** Content-Length 가 상한을 넘어 래핑 자체를 건너뛰었다 */
    OVERSIZE,
    /** 길이를 모르는 본문이 캐시 상한을 넘어 버렸다 (잘린 JSON 은 분석에 못 쓴다) */
    TRUNCATED,
    /** 401/403 등으로 인증인가 필터쪽에서 예외가 나가지고 컨트롤러가 본문을 읽지 않았다 */
    UNREAD,
    /** 설정(body-excluded-paths)으로 본문 수집을 끈 경로다 (인증 토큰 등 민감 본문) */
    EXCLUDED,
    /** 캡처는 됐지만 저장 단계에서 JSON 으로 파싱되지 않았다 (문법 오류, 과도한 깊이·숫자 길이) */
    INVALID_JSON,
}
