package com.limbing.limbing.rank.internal.segment.service.kog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.GymApi;
import com.limbing.limbing.gym.GymDifficultyInfo;
import com.limbing.limbing.gym.GymInfo;
import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.cache.RankCacheAdapter;
import com.limbing.limbing.rank.internal.segment.dto.KogBoardResponse;
import com.limbing.limbing.rank.internal.segment.repository.SegmentBoardQueryRepository;
import com.limbing.limbing.rank.internal.segment.repository.UserDifficultyCompletionRow;
import com.limbing.limbing.rank.internal.segment.service.common.DifficultyCompletionLoader;
import com.limbing.limbing.rank.internal.segment.service.common.DifficultyCompletionReader;
import com.limbing.limbing.rank.internal.segment.service.common.SegmentBoardSupport;
import com.limbing.limbing.rank.internal.segment.service.common.WithdrawnUserExcluder;
import com.limbing.limbing.support.NoOpTransactionManager;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserSummaryInfo;

/**
 * 세그먼트 보드 조회에서 캐시(Redis)는 트랜잭션 밖, DB 읽기는 트랜잭션 안에서 일어나는지 실제 트랜잭션 프록시로 본다.
 * 보드 ranker 처럼 package-private 클래스의 {@code @Transactional} 메서드가 프록시를 타는지도 함께 확인된다.
 *
 * <p>KOG 는 보드 캐시 미스 안에서 집계 캐시를 한 번 더 거친다. 바깥 계산을 통째로 트랜잭션으로 묶으면 안쪽 캐시가
 * 트랜잭션 안으로 들어가므로, 그 경로를 일부러 태운다.
 */
@SpringJUnitConfig(SegmentBoardTransactionBoundaryTest.Config.class)
@DisplayName("세그먼트 보드 조회 트랜잭션 경계")
class SegmentBoardTransactionBoundaryTest {

    private static final Long VIEWER_ID = 7L;
    private static final Long GYM_ID = 1L;
    private static final Long GYM_DIFFICULTY_ID = 100L;

    private final List<String> cacheCalls = new ArrayList<>();
    private final List<Boolean> cacheInTransaction = new ArrayList<>();
    private final List<String> dbReads = new ArrayList<>();
    private final List<Boolean> dbReadInTransaction = new ArrayList<>();

    @Autowired
    private KogBoardQueryService kogBoardQueryService;
    @Autowired
    private GymApi gymApi;
    @Autowired
    private UserApi userApi;
    @Autowired
    private ClassificationApi classificationApi;
    @Autowired
    private StandardDifficultyApi standardDifficultyApi;
    @Autowired
    private SegmentBoardQueryRepository repository;
    @Autowired
    private RankCacheAdapter rankCacheAdapter;

    @BeforeEach
    void setUp() {
        // 캐시는 늘 미스로 흉내 내 계산을 태운다.
        given(rankCacheAdapter.getOrLoad(anyString(), any(), any())).willAnswer(invocation -> {
            cacheCalls.add(invocation.getArgument(0));
            cacheInTransaction.add(TransactionSynchronizationManager.isActualTransactionActive());
            return ((Supplier<?>) invocation.getArgument(2)).get();
        });

        given(gymApi.getGymInfos(anyCollection())).willAnswer(dbRead("gym", Map.of(GYM_ID, mock(GymInfo.class))));
        given(userApi.getTimeZone(VIEWER_ID)).willAnswer(dbRead("timezone", ZoneId.of("UTC")));
        given(classificationApi.getConfirmedDifficulties(GYM_ID)).willAnswer(dbRead("difficulties",
                List.of(new GymDifficultyInfo(GYM_DIFFICULTY_ID, null, 1, 5L))));
        given(repository.countCompletionsByUserAndDifficulty(eq(GYM_ID), any())).willAnswer(dbRead("completions",
                List.of(new UserDifficultyCompletionRow(VIEWER_ID, GYM_DIFFICULTY_ID, 3L))));
        given(standardDifficultyApi.getStandardDifficulties(anyCollection())).willAnswer(dbRead("standards",
                Map.of(GYM_DIFFICULTY_ID, Optional.of(new StandardDifficultyInfo(5L, "V3", 300)))));
        given(userApi.getActiveUserIds(anyCollection())).willAnswer(dbRead("active", Set.of(VIEWER_ID)));
        given(userApi.getBlockedUserIdsEitherDirection(anyLong())).willAnswer(dbRead("blocked", Set.of()));
        given(userApi.getActiveUserSummaries(anyCollection())).willAnswer(dbRead("summaries",
                List.of(new UserSummaryInfo(VIEWER_ID, "me", null, null))));
    }

    @Test
    @DisplayName("KOG 보드: 보드·집계 캐시 호출은 모두 트랜잭션 밖이고, DB 읽기는 모두 트랜잭션 안이다")
    void shouldCallCachesOutsideTransaction_whenKogBoardMissesBothCaches() {
        KogBoardResponse response = kogBoardQueryService.getBoard(VIEWER_ID, GYM_ID, "MONTH", null, 20);

        assertThat(cacheCalls).hasSize(2);
        assertThat(cacheInTransaction).containsOnly(false);
        assertThat(dbReads).contains("gym", "timezone", "difficulties", "completions", "standards", "active",
                "summaries");
        assertThat(dbReadInTransaction).containsOnly(true);
        assertThat(response.rows()).hasSize(1);
    }

    private <T> Answer<T> dbRead(String name, T result) {
        return invocation -> {
            dbReads.add(name);
            dbReadInTransaction.add(TransactionSynchronizationManager.isActualTransactionActive());
            return result;
        };
    }

    @Configuration
    @EnableTransactionManagement
    static class Config {

        @Bean
        PlatformTransactionManager transactionManager() {
            return new NoOpTransactionManager();
        }

        @Bean
        GymApi gymApi() {
            return mock(GymApi.class);
        }

        @Bean
        UserApi userApi() {
            return mock(UserApi.class);
        }

        @Bean
        ClassificationApi classificationApi() {
            return mock(ClassificationApi.class);
        }

        @Bean
        StandardDifficultyApi standardDifficultyApi() {
            return mock(StandardDifficultyApi.class);
        }

        @Bean
        SegmentBoardQueryRepository segmentBoardQueryRepository() {
            return mock(SegmentBoardQueryRepository.class);
        }

        @Bean
        RankCacheAdapter rankCacheAdapter() {
            return mock(RankCacheAdapter.class);
        }

        @Bean
        SegmentBoardSupport segmentBoardSupport(GymApi gymApi, UserApi userApi) {
            return new SegmentBoardSupport(gymApi, userApi);
        }

        @Bean
        WithdrawnUserExcluder withdrawnUserExcluder(UserApi userApi) {
            return new WithdrawnUserExcluder(userApi);
        }

        @Bean
        DifficultyCompletionReader difficultyCompletionReader(SegmentBoardQueryRepository repository) {
            return new DifficultyCompletionReader(repository);
        }

        @Bean
        DifficultyCompletionLoader difficultyCompletionLoader(RankCacheAdapter rankCacheAdapter,
                DifficultyCompletionReader reader) {
            return new DifficultyCompletionLoader(rankCacheAdapter, reader);
        }

        @Bean
        KogStandingsRanker kogStandingsRanker(ClassificationApi classificationApi,
                StandardDifficultyApi standardDifficultyApi, WithdrawnUserExcluder withdrawnUserExcluder) {
            return new KogStandingsRanker(classificationApi, standardDifficultyApi, withdrawnUserExcluder);
        }

        @Bean
        KogStandingsLoader kogStandingsLoader(RankCacheAdapter rankCacheAdapter, KogStandingsRanker ranker,
                DifficultyCompletionLoader completionLoader, DifficultyCompletionReader completionReader) {
            return new KogStandingsLoader(rankCacheAdapter, ranker, completionLoader, completionReader);
        }

        @Bean
        KogBoardQueryService kogBoardQueryService(SegmentBoardSupport support, KogStandingsLoader loader) {
            return new KogBoardQueryService(support, loader);
        }
    }
}
