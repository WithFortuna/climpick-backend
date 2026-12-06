package com.limbing.limbing.rank.internal.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * [INTERNAL] 랭크 성취 알림 설정 (RANK-008).
 *
 * <p>구간 목록이 어긋나면(비어 있음·역순·중복·0 이하) 진입 판정이 조용히 틀어지므로 기동을 실패시킨다(AC12).
 *
 * @param leaderboardBands        전체 리더보드 진입 구간. 양수·오름차순·중복 없음
 * @param segmentMinPopulation    세그먼트 TOP3 판정 최소 모집단. 미만이면 판정하지 않는다
 * @param notifyEnabled           kill switch. false 면 레이팅 경로(A·B·D)는 스냅샷만 덮어쓰고 알리지 않으며,
 *                                세그먼트 경로(C)는 평가 자체를 건너뛴다(플래그 미갱신)
 * @param executorQueueCapacity   평가 풀 대기열 크기
 * @param evaluationTimeoutSeconds 평가·덮어쓰기 트랜잭션 timeout. 스냅샷 잠금을 기다리며 커넥션을 쥐는 시간의 상한이다
 */
@ConfigurationProperties(prefix = "limbing.rank.achievement")
public record RankAchievementProperties(
        @DefaultValue({"1", "3", "10", "50", "100"}) List<Integer> leaderboardBands,
        @DefaultValue("0") int segmentMinPopulation,
        @DefaultValue("true") boolean notifyEnabled,
        @DefaultValue("500") int executorQueueCapacity,
        @DefaultValue("5") int evaluationTimeoutSeconds
) {

    private static final String PREFIX = "limbing.rank.achievement.";

    public RankAchievementProperties {
        requireAscendingPositiveBands(leaderboardBands);
        if (segmentMinPopulation < 0) {
            throw new IllegalArgumentException(
                    PREFIX + "segment-min-population must not be negative: " + segmentMinPopulation);
        }
        if (executorQueueCapacity < 1) {
            throw new IllegalArgumentException(
                    PREFIX + "executor-queue-capacity must be positive: " + executorQueueCapacity);
        }
        if (evaluationTimeoutSeconds < 1) {
            throw new IllegalArgumentException(
                    PREFIX + "evaluation-timeout-seconds must be at least 1: " + evaluationTimeoutSeconds);
        }
        leaderboardBands = List.copyOf(leaderboardBands);
    }

    /** 순위 판독은 이 구간까지만 센다. 더 아래 순위는 진입 판정에 쓰이지 않는다. */
    public int maxLeaderboardBand() {
        return leaderboardBands.getLast();
    }

    private static void requireAscendingPositiveBands(List<Integer> bands) {
        if (bands == null || bands.isEmpty()) {
            throw new IllegalArgumentException(PREFIX + "leaderboard-bands must not be empty");
        }
        Integer previous = null;
        for (Integer band : bands) {
            if (band == null || band < 1) {
                throw new IllegalArgumentException(PREFIX + "leaderboard-bands must be positive: " + bands);
            }
            if (previous != null && band <= previous) {
                throw new IllegalArgumentException(
                        PREFIX + "leaderboard-bands must strictly ascend without duplicates: " + bands);
            }
            previous = band;
        }
    }
}
