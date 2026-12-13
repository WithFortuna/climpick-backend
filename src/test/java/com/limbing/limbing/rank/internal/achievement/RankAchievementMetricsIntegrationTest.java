package com.limbing.limbing.rank.internal.achievement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.EvaluationPath;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshMode;
import com.limbing.limbing.support.IntegrationTestSupport;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * 랭크 성취 운영 메트릭이 기동 시점에 등록되는지 본다 (RANK-008 S6). 대시보드·경보가 이름과 태그로 찾으므로,
 * 한 번도 기록되지 않은 경로·유형도 0 으로 보여야 한다.
 */
@DisplayName("랭크 성취 메트릭 등록 통합 테스트")
class RankAchievementMetricsIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    @DisplayName("게이지·카운터·타이머가 이름과 태그대로 등록된다")
    void shouldRegisterAllMeters_whenContextStarts() {
        // when & then
        assertThat(meterRegistry.find("rank.achievement.event.publication.pending").gauge()).isNotNull();
        assertThat(meterRegistry.find("rank.achievement.event.publication.oldest.age.seconds").gauge()).isNotNull();
        assertThat(meterRegistry.find("rank.achievement.executor.queue.size").gauge()).isNotNull();
        assertThat(meterRegistry.find("rank.achievement.rejected").counter()).isNotNull();
        assertThat(meterRegistry.find("rank.achievement.silent.failed").counter()).isNotNull();
        for (RatingRefreshMode mode : RatingRefreshMode.values()) {
            assertThat(meterRegistry.find("rank.achievement.applied").tag("mode", mode.name()).counter())
                    .as("applied mode=%s", mode).isNotNull();
        }
        for (String kind : new String[] {"TIER_PROMOTED", "LEADERBOARD_BAND_ENTERED", "SEGMENT_TOP3_ENTERED",
                "PERSONAL_BEST_UPDATED"}) {
            assertThat(meterRegistry.find("rank.achievement.unlocked").tag("type", kind).counter())
                    .as("unlocked type=%s", kind).isNotNull();
        }
        for (EvaluationPath path : EvaluationPath.values()) {
            assertThat(meterRegistry.find("rank.achievement.evaluation").tag("path", path.name()).timer())
                    .as("evaluation path=%s", path).isNotNull();
        }
    }
}
