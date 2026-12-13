package com.limbing.limbing.record.internal.statistics.cache;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;

import com.limbing.limbing.record.internal.statistics.StatisticsChangedEvent;

@ExtendWith(MockitoExtension.class)
@DisplayName("StatisticsCacheInvalidationListener 단위 테스트")
class StatisticsCacheInvalidationListenerTest {

    private static final Long USER_ID = 1L;

    @Mock
    private StatisticsCacheAdapter statisticsCacheAdapter;

    @InjectMocks
    private StatisticsCacheInvalidationListener listener;

    @Test
    @DisplayName("통계 변경 이벤트를 받으면 그 사용자의 캐시 버전을 올린다")
    void shouldBumpVersion_whenStatisticsChanged() {
        listener.handle(new StatisticsChangedEvent(USER_ID));

        then(statisticsCacheAdapter).should().bumpVersion(USER_ID);
    }

    @Test
    @DisplayName("Redis 실패는 삼키지 않고 다시 던져 publication 이 재발행되게 한다")
    void shouldRethrow_whenBumpFails() {
        willThrow(new RedisConnectionFailureException("down")).given(statisticsCacheAdapter).bumpVersion(USER_ID);

        assertThatThrownBy(() -> listener.handle(new StatisticsChangedEvent(USER_ID)))
                .isInstanceOf(RedisConnectionFailureException.class);
    }
}
