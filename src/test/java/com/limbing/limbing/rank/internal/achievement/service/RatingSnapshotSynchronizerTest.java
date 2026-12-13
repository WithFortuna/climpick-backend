package com.limbing.limbing.rank.internal.achievement.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willAnswer;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.rank.internal.achievement.monitoring.RankAchievementMetrics;

/** 알리지 않는 스냅샷 동기화는 best-effort 다 — 실패를 던지지 않고, 한 사용자의 실패가 나머지를 막지 않는다. */
@DisplayName("성취 스냅샷 동기화")
@ExtendWith(MockitoExtension.class)
class RatingSnapshotSynchronizerTest {

    @Mock
    private RatingSnapshotOverwriter ratingSnapshotOverwriter;
    @Mock
    private RankAchievementMetrics rankAchievementMetrics;

    @InjectMocks
    private RatingSnapshotSynchronizer synchronizer;

    @Test
    @DisplayName("한 사용자가 실패해도 나머지를 맞추고 실패를 센다")
    void shouldContinueAndCountFailure_whenOneOverwriteFails() {
        // given
        // strict stubs 는 다른 인자의 호출을 스터빙 불일치로 던지므로 인자를 답 안에서 가른다.
        willAnswer(invocation -> {
            if (invocation.<Long>getArgument(0) == 2L) {
                throw new IllegalStateException("lock timeout");
            }
            return null;
        }).given(ratingSnapshotOverwriter).overwrite(anyLong());

        // when & then
        assertThatCode(() -> synchronizer.syncAll(List.of(1L, 2L, 3L))).doesNotThrowAnyException();
        then(ratingSnapshotOverwriter).should().overwrite(1L);
        then(ratingSnapshotOverwriter).should().overwrite(3L);
        then(rankAchievementMetrics).should().recordSilentFailure();
    }
}
