package com.limbing.limbing.rank.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.limbing.limbing.rank.internal.achievement.domain.AchievementTransitions;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.rank.internal.util.PacePusherScoreTable;

/** [INTERNAL] 랭크 보드 설정 바인딩. */
@Configuration
@EnableConfigurationProperties({PacePusherProperties.class, LookbackBandProperties.class,
        RankAchievementProperties.class})
public class RankConfig {

    /** 산식은 유틸이 갖고 계수만 설정에서 주입한다 — 그래야 점수 표를 컨테이너 없이 테스트한다. */
    @Bean
    PacePusherScoreTable pacePusherScoreTable(PacePusherProperties properties) {
        return PacePusherScoreTable.from(properties);
    }

    /** 성취 전이 규칙도 도메인이 갖고 구간만 설정에서 주입한다. */
    @Bean
    AchievementTransitions achievementTransitions(TierResolver tierResolver, RankAchievementProperties properties) {
        return new AchievementTransitions(tierResolver, properties.leaderboardBands());
    }
}
