package com.limbing.limbing.rank.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * [INTERNAL] Pace Pusher 산식 계수 (RANK-005 ⑥).
 *
 * <p>점수 = {@code k × ln(1 + v / c0) + completionPoint × c}. 계수가 0 이하이면 로그 곡선이 뒤집히거나
 * 0 으로 나누게 되어 순위가 조용히 틀어지므로 기동을 실패시킨다.
 */
@Validated
@ConfigurationProperties(prefix = "limbing.rank.segment.pace-pusher")
public record PacePusherProperties(
        @NotNull @Valid Curve monthly,
        @NotNull @Valid Curve yearly,
        @PositiveOrZero int completionPoint
) {

    /** 방문 항 {@code k × ln(1 + v / c0)} 의 계수. */
    public record Curve(double k, double c0) {

        public Curve {
            if (!(k > 0) || Double.isInfinite(k)) {
                throw new IllegalArgumentException("limbing.rank.segment.pace-pusher k must be positive: " + k);
            }
            if (!(c0 > 0) || Double.isInfinite(c0)) {
                throw new IllegalArgumentException("limbing.rank.segment.pace-pusher c0 must be positive: " + c0);
            }
        }
    }

    public PacePusherProperties {
        if (monthly == null || yearly == null) {
            throw new IllegalArgumentException("limbing.rank.segment.pace-pusher requires both monthly and yearly");
        }
        if (completionPoint < 0) {
            throw new IllegalArgumentException(
                    "limbing.rank.segment.pace-pusher.completion-point must not be negative: " + completionPoint);
        }
    }
}
