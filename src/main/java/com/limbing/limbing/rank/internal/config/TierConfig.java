package com.limbing.limbing.rank.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.limbing.limbing.rank.internal.tier.TierResolver;

/** [INTERNAL] 티어 컷 표 바인딩. 보드 설정과 떼어 두어 컷 표 검증을 이 설정만으로 띄워 볼 수 있다. */
@Configuration
@EnableConfigurationProperties(ProfileTierProperties.class)
public class TierConfig {

    /** 판정 규칙은 도메인이 갖고, 컷 표만 설정에서 주입한다 — 그래야 판정을 컨테이너 없이 테스트한다. */
    @Bean
    TierResolver tierResolver(ProfileTierProperties properties) {
        return new TierResolver(properties.toCuts());
    }
}
