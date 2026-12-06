package com.limbing.limbing.common.web.idempotency;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param enabled          false 면 필터가 헤더를 무시한다 (장애 시 긴급 우회용)
 * @param keyMaxLength     Idempotency-Key 헤더 값 최대 길이
 * @param lease            IN_PROGRESS 행의 점유 시간. 이 시간이 지나도 완료되지 않은 행은 죽은 요청으로 보고 재시도가 넘겨받는다
 * @param retention        완료된 키를 보관하는 기간. 지나면 정리 배치가 지우고 같은 키의 재전송은 새 요청으로 처리된다
 * @param responseMaxBytes 저장할 응답 본문 상한. 넘으면 저장하지 않고 키를 풀어 재전송이 다시 실행되게 한다
 * @param purgeBatchSize   정리 배치가 한 번에 지우는 행 수
 */
@ConfigurationProperties(prefix = "idempotency")
public record IdempotencyProperties(
        boolean enabled,
        int keyMaxLength,
        Duration lease,
        Duration retention,
        int responseMaxBytes,
        int purgeBatchSize
) {
    public IdempotencyProperties {
        if (keyMaxLength <= 0 || keyMaxLength > IdempotencyKey.KEY_COLUMN_LENGTH) {
            throw new IllegalArgumentException(
                    "idempotency.key-max-length must be in 1.." + IdempotencyKey.KEY_COLUMN_LENGTH + ": " + keyMaxLength);
        }
        if (lease == null || lease.isNegative() || lease.isZero()) {
            throw new IllegalArgumentException("idempotency.lease must be positive: " + lease);
        }
        if (retention == null || retention.compareTo(lease) <= 0) {
            throw new IllegalArgumentException("idempotency.retention must be longer than lease: " + retention);
        }
        if (responseMaxBytes <= 0) {
            throw new IllegalArgumentException("idempotency.response-max-bytes must be positive: " + responseMaxBytes);
        }
        if (purgeBatchSize <= 0) {
            throw new IllegalArgumentException("idempotency.purge-batch-size must be positive: " + purgeBatchSize);
        }
    }
}
