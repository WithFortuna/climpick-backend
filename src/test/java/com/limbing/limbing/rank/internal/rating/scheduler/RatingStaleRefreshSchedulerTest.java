package com.limbing.limbing.rank.internal.rating.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotSynchronizer;
import com.limbing.limbing.rank.internal.rating.repository.RatingQueryRepository;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshService;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** stale 갱신 배치는 알리지 않고, 반영된 사용자의 성취 스냅샷만 루프 뒤에 한 번에 맞춘다 (RANK-008 AC9). */
@DisplayName("stale 레이팅 갱신 배치")
@ExtendWith(MockitoExtension.class)
class RatingStaleRefreshSchedulerTest {

    @Mock
    private RatingQueryRepository ratingQueryRepository;
    @Mock
    private RatingRefreshService ratingRefreshService;
    @Mock
    private RatingSnapshotSynchronizer ratingSnapshotSynchronizer;
    @Mock
    private RankAchievementMetrics rankAchievementMetrics;

    private RatingStaleRefreshScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new RatingStaleRefreshScheduler(ratingQueryRepository, ratingRefreshService,
                ratingSnapshotSynchronizer, rankAchievementMetrics, new SimpleMeterRegistry());
    }

    @Test
    @DisplayName("모두를 반영한 뒤 반영된 사용자만 스냅샷을 맞춘다")
    void shouldSyncAppliedUsersAfterLoop_whenStaleRefreshed() {
        // given
        given(ratingQueryRepository.findUserIdsWithRecordsBetween(any(), any())).willReturn(List.of(1L, 2L, 3L));
        given(ratingRefreshService.refresh(1L)).willReturn(true);
        given(ratingRefreshService.refresh(2L)).willThrow(new IllegalStateException("boom"));
        given(ratingRefreshService.refresh(3L)).willReturn(true);

        // when
        scheduler.refreshStaleRatings();

        // then
        InOrder order = inOrder(ratingRefreshService, ratingSnapshotSynchronizer);
        order.verify(ratingRefreshService).refresh(1L);
        order.verify(ratingRefreshService).refresh(2L);
        order.verify(ratingRefreshService).refresh(3L);
        order.verify(ratingSnapshotSynchronizer).syncAll(List.of(1L, 3L));
    }
}
