package com.limbing.limbing.rank.internal.rating.event;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskRejectedException;

import com.limbing.limbing.rank.internal.achievement.event.RatingAppliedEvent;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;
import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics.AppliedMode;
import com.limbing.limbing.rank.internal.rating.service.RatingRefreshService;
import com.limbing.limbing.record.RatingPopulationChangedEvent;

/**
 * 사용자 행동이 띄운 레이팅 재계산 뒤 성취 평가 이벤트를 내는지 본다 (RANK-008). 평가는 best-effort 라 발행 실패가
 * 재계산 실패로 번지면 안 된다.
 */
@DisplayName("모집단 변경 레이팅 리스너")
@ExtendWith(MockitoExtension.class)
class RatingPopulationChangedListenerTest {

    private static final Long USER_ID = 1L;

    @Mock
    private RatingRefreshService ratingRefreshService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private RankAchievementMetrics rankAchievementMetrics;

    @InjectMocks
    private RatingPopulationChangedListener listener;

    @Test
    @DisplayName("반영되면 성취 평가 이벤트를 내고 NOTIFY 반영을 센다")
    void shouldPublishEvaluation_whenRatingApplied() {
        // given
        given(ratingRefreshService.refresh(USER_ID)).willReturn(true);

        // when
        listener.handle(new RatingPopulationChangedEvent(USER_ID));

        // then
        then(eventPublisher).should().publishEvent(new RatingAppliedEvent(USER_ID));
        then(rankAchievementMetrics).should().recordApplied(AppliedMode.NOTIFY);
    }

    @Test
    @DisplayName("더 새로운 version 에 밀려 버려지면 평가하지 않는다 — 대신 반영하는 재계산이 평가한다")
    void shouldNotPublishEvaluation_whenRatingSuperseded() {
        // given
        given(ratingRefreshService.refresh(USER_ID)).willReturn(false);

        // when
        listener.handle(new RatingPopulationChangedEvent(USER_ID));

        // then
        then(eventPublisher).shouldHaveNoInteractions();
        then(rankAchievementMetrics).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("평가 풀이 가득 차 발행이 거부돼도 재계산은 실패하지 않는다")
    void shouldSwallowRejection_whenAchievementPoolSaturated() {
        // given
        given(ratingRefreshService.refresh(USER_ID)).willReturn(true);
        willThrow(new TaskRejectedException("queue full")).given(eventPublisher).publishEvent(any(Object.class));

        // when & then
        assertThatCode(() -> listener.handle(new RatingPopulationChangedEvent(USER_ID))).doesNotThrowAnyException();
    }
}
