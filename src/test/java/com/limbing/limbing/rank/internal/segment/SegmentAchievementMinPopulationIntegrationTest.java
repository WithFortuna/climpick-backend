package com.limbing.limbing.rank.internal.segment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import com.limbing.limbing.rank.RankAchievement.SegmentTop3Entered;
import com.limbing.limbing.rank.internal.segment.service.SegmentAchievementEvaluator;
import com.limbing.limbing.rank.internal.segment.service.SegmentAchievementScope;
import com.limbing.limbing.rank.internal.segment.service.SegmentBoard;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;
import com.limbing.limbing.support.AsyncSideEffectSupport;
import com.limbing.limbing.support.rank.RankSeedSupport;

/** 세그먼트 TOP3 최소 모집단 N(RANK-008 AC3). 기본값 0 과 다른 값을 쓰므로 컨텍스트를 따로 띄운다. */
@TestPropertySource(properties = "limbing.rank.achievement.segment-min-population=3")
@DisplayName("세그먼트 TOP3 최소 모집단 통합 테스트")
class SegmentAchievementMinPopulationIntegrationTest extends RankSeedSupport {

    @Autowired
    private SegmentAchievementEvaluator segmentAchievementEvaluator;

    private final List<Long> seededUserIds = new ArrayList<>();
    private Long gym;

    @AfterEach
    void cleanUpAchievements() {
        AsyncSideEffectSupport.cleanupAchievementSideEffects(jdbcTemplate, rankAchievementExecutor, seededUserIds);
        if (gym != null) {
            jdbcTemplate.update("DELETE FROM rank_segment_standings WHERE gym_id = ?", gym);
            jdbcTemplate.update("DELETE FROM rank_segment_scope_locks WHERE gym_id = ?", gym);
        }
        seededUserIds.clear();
    }

    @Test
    @DisplayName("보드 모집단이 N 미만이면 판정하지 않고 N 이 되면 TOP3 진입을 판정한다")
    void shouldSkipUntilPopulationReachesMinimum_whenMinimumConfigured() {
        // given
        gym = insertGym(true);
        long difficulty = insertMappedDifficulty(gym, "V3", 1, "V3");
        long first = user();
        long second = user();
        completed(first, gym, difficulty, dayThisMonth(1));
        completed(second, gym, difficulty, dayThisMonth(1));

        // when
        List<SegmentTop3Entered> belowMinimum = evaluate(second, difficulty);

        // then
        assertThat(belowMinimum).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rank_segment_standings WHERE gym_id = ?",
                Integer.class, gym)).isZero();

        // when: 세 번째 사용자가 들어와 모집단이 N 에 닿는다
        long third = user();
        completed(third, gym, difficulty, dayThisMonth(1));
        List<SegmentTop3Entered> atMinimum = evaluate(third, difficulty);

        // then
        assertThat(atMinimum).extracting(SegmentTop3Entered::board)
                .contains(SegmentBoard.CHAMPION.name(), SegmentBoard.PACE_PUSHER.name(), SegmentBoard.KOG.name());
        assertThat(atMinimum).extracting(SegmentTop3Entered::periodType)
                .contains(SegmentPeriod.MONTH.name(), SegmentPeriod.YEAR.name());
    }

    private long user() {
        long userId = insertUser();
        seededUserIds.add(userId);
        return userId;
    }

    private List<SegmentTop3Entered> evaluate(long userId, long difficulty) {
        return segmentAchievementEvaluator.evaluate(userId, gym, gymNameOf(gym), null,
                SegmentAchievementScope.forPublishedRecord(today(), dayThisMonth(1), difficulty));
    }
}
