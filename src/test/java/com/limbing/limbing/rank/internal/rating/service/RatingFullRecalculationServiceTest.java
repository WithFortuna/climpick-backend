package com.limbing.limbing.rank.internal.rating.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.AppliedMode;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotSynchronizer;
import com.limbing.limbing.rank.internal.rating.repository.RatingQueryRepository;
import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;

/**
 * 전체 재계산은 알리지 않고, 모두를 반영한 뒤에 성취 스냅샷을 한 번에 맞춘다 (RANK-008).
 *
 * <p>순위는 모두의 레이팅이 바뀐 뒤에야 정해지므로 동기화는 루프 뒤여야 하고, 반영 여부와 상관없이 대상 전원이어야 한다.
 */
@DisplayName("전체 레이팅 재계산")
@ExtendWith(MockitoExtension.class)
class RatingFullRecalculationServiceTest {

    @Mock
    private UserRatingJpaRepository userRatingJpaRepository;
    @Mock
    private RatingQueryRepository ratingQueryRepository;
    @Mock
    private RatingVersionService ratingVersionService;
    @Mock
    private RatingRefreshService ratingRefreshService;
    @Mock
    private RatingSnapshotSynchronizer ratingSnapshotSynchronizer;
    @Mock
    private RankAchievementMetrics rankAchievementMetrics;
    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private RatingFullRecalculationService service;

    @Test
    @DisplayName("모두를 반영한 뒤 대상 전원의 스냅샷을 한 번에 맞춘다 — 실패·버려진 사용자도 순위가 움직이므로 포함한다")
    void shouldSyncAllTargetsAfterLoop_whenRecalculated() {
        // given
        given(userRatingJpaRepository.findAllUserIds()).willReturn(List.of(1L, 2L, 3L));
        given(ratingQueryRepository.findUserIdsWithRecordsBetween(any(), any())).willReturn(List.of());
        given(ratingRefreshService.refresh(1L)).willReturn(true);
        given(ratingRefreshService.refresh(2L)).willThrow(new IllegalStateException("boom"));
        given(ratingRefreshService.refresh(3L)).willReturn(false);

        // when
        service.recalculateAll();

        // then
        InOrder order = inOrder(ratingRefreshService, ratingSnapshotSynchronizer);
        order.verify(ratingRefreshService).refresh(1L);
        order.verify(ratingRefreshService).refresh(2L);
        order.verify(ratingRefreshService).refresh(3L);
        order.verify(ratingSnapshotSynchronizer).syncAll(List.of(1L, 2L, 3L));
        then(ratingSnapshotSynchronizer).should(never()).sync(any());
        then(rankAchievementMetrics).should().recordApplied(AppliedMode.SILENT);
    }
}
