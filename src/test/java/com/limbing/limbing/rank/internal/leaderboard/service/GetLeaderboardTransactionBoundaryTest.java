package com.limbing.limbing.rank.internal.leaderboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.rank.internal.tier.TierResolver;
import com.limbing.limbing.rank.internal.tier.UserRatingQueryService;
import com.limbing.limbing.record.HomeGymApi;
import com.limbing.limbing.support.NoOpTransactionManager;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserRatingInfo;
import com.limbing.limbing.user.UserResponse;

/**
 * 캐시(Redis)는 트랜잭션 밖에서, DB 읽기는 트랜잭션 안에서 일어나는지 실제 프록시로 본다.
 * 캐시 호출 중에 트랜잭션이 살아 있으면 그동안 DB 커넥션을 쥐고 있다는 뜻이다.
 */
@SpringJUnitConfig(GetLeaderboardTransactionBoundaryTest.Config.class)
@DisplayName("리더보드 조회 트랜잭션 경계")
class GetLeaderboardTransactionBoundaryTest {

    private static final Long VIEWER_ID = 1L;
    private static final Long RANKED_ID = 10L;

    @Autowired
    private GetLeaderboardUseCase getLeaderboardUseCase;
    @Autowired
    private RecordingCachePort cachePort;
    @Autowired
    private UserApi userApi;

    @Test
    @DisplayName("캐시 조회·저장은 트랜잭션 밖이고, 요청자 읽기와 캐시 미스 시 페이지 읽기는 트랜잭션 안이다")
    void shouldCallCacheOutsideTransaction() {
        List<Boolean> viewerRead = new ArrayList<>();
        List<Boolean> pageRead = new ArrayList<>();
        given(userApi.getUsersByIds(anyList())).willAnswer(invocation -> {
            viewerRead.add(TransactionSynchronizationManager.isActualTransactionActive());
            return List.of(new UserResponse(VIEWER_ID, "viewer", null, null, "USER"));
        });
        given(userApi.getActiveUserSummaries(anyList())).willAnswer(invocation -> {
            pageRead.add(TransactionSynchronizationManager.isActualTransactionActive());
            return List.of();
        });

        getLeaderboardUseCase.getLeaderboard(VIEWER_ID, null, null, 20);

        assertThat(viewerRead).containsExactly(true);
        assertThat(cachePort.activeBeforeLoad).isFalse();
        assertThat(pageRead).containsExactly(true);
        assertThat(cachePort.activeAfterLoad).isFalse();
    }

    /** 미스를 흉내 낸다 — loader 를 부르고, 부르기 전후의 트랜잭션 상태를 남긴다. */
    static class RecordingCachePort implements LeaderboardCachePort {

        Boolean activeBeforeLoad;
        Boolean activeAfterLoad;

        @Override
        public <T> T getOrLoad(String key, Class<T> type, Supplier<T> loader) {
            activeBeforeLoad = TransactionSynchronizationManager.isActualTransactionActive();
            T loaded = loader.get();
            activeAfterLoad = TransactionSynchronizationManager.isActualTransactionActive();
            return loaded;
        }
    }

    @Configuration
    @EnableTransactionManagement
    static class Config {

        @Bean
        PlatformTransactionManager transactionManager() {
            return new NoOpTransactionManager();
        }

        @Bean
        UserApi userApi() {
            return mock(UserApi.class);
        }

        @Bean
        RecordingCachePort cachePort() {
            return new RecordingCachePort();
        }

        @Bean
        LeaderboardLoader leaderboardLoader(UserApi userApi) {
            UserRatingQueryService ratings = mock(UserRatingQueryService.class);
            given(ratings.getRating(anyLong())).willReturn(UserRatingInfo.unrated());
            LeaderboardPopulationLoader populationLoader = mock(LeaderboardPopulationLoader.class);
            given(populationLoader.load()).willReturn(new LeaderboardPopulation(
                    List.of(new LeaderboardEntry(RANKED_ID, new BigDecimal("900.0"), 10))));
            return new LeaderboardLoader(userApi, mock(ClassificationApi.class), mock(HomeGymApi.class), ratings,
                    populationLoader, mock(TierResolver.class));
        }

        @Bean
        GetLeaderboardService getLeaderboardService(LeaderboardLoader leaderboardLoader,
                RecordingCachePort cachePort) {
            return new GetLeaderboardService(leaderboardLoader, cachePort);
        }
    }
}
