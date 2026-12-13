package com.limbing.limbing.rank.internal.rating.event;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.AppliedMode;
import com.limbing.limbing.rank.internal.achievement.service.RatingSnapshotSynchronizer;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshService;
import com.limbing.limbing.record.RatingScoreChangedEvent;

/** 관리자 정정이 띄운 레이팅 재계산은 알리지 않고 스냅샷만 맞춘다 (RANK-008 AC9). */
@DisplayName("표본 점수 변경 레이팅 리스너")
@ExtendWith(MockitoExtension.class)
class RatingScoreChangedListenerTest {

    private static final Long USER_ID = 1L;

    @Mock
    private RatingRefreshService ratingRefreshService;
    @Mock
    private RatingSnapshotSynchronizer ratingSnapshotSynchronizer;
    @Mock
    private RankAchievementMetrics rankAchievementMetrics;

    @InjectMocks
    private RatingScoreChangedListener listener;

    @Test
    @DisplayName("반영되면 같은 스레드에서 스냅샷을 맞추고 SILENT 반영을 센다")
    void shouldSyncSnapshot_whenRatingApplied() {
        // given
        given(ratingRefreshService.refresh(USER_ID)).willReturn(true);

        // when
        listener.handle(new RatingScoreChangedEvent(USER_ID));

        // then
        then(ratingSnapshotSynchronizer).should().sync(USER_ID);
        then(rankAchievementMetrics).should().recordApplied(AppliedMode.SILENT);
    }

    @Test
    @DisplayName("버려진 재계산은 스냅샷을 건드리지 않는다")
    void shouldNotSyncSnapshot_whenRatingSuperseded() {
        // given
        given(ratingRefreshService.refresh(USER_ID)).willReturn(false);

        // when
        listener.handle(new RatingScoreChangedEvent(USER_ID));

        // then
        then(ratingSnapshotSynchronizer).shouldHaveNoInteractions();
    }
}
