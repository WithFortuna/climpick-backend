package com.limbing.limbing.rank.internal.leaderboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardPageSnapshot;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardRatingResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardRowResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardScope;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardLoader.LeaderboardView;
import com.limbing.limbing.rank.internal.util.LeaderboardCursor;

@ExtendWith(MockitoExtension.class)
@DisplayName("GetLeaderboardService 단위 테스트")
class GetLeaderboardServiceTest {

    private static final Long VIEWER_ID = 1L;
    private static final Long BLOCKED_ID = 2L;
    private static final Long OTHER_ID = 3L;
    private static final LeaderboardPopulation POPULATION = LeaderboardPopulation.empty();

    @Mock
    private LeaderboardLoader leaderboardLoader;
    @Mock
    private LeaderboardCachePort leaderboardCachePort;

    @InjectMocks
    private GetLeaderboardService getLeaderboardService;

    @Test
    @DisplayName("첫 페이지 캐시 히트면 페이지를 DB 에서 읽지 않는다")
    void shouldNotLoadPage_whenFirstPageCached() {
        given(leaderboardLoader.loadView(VIEWER_ID, LeaderboardScope.ALL)).willReturn(view(Set.of()));
        LeaderboardPageSnapshot cached = snapshot(row(OTHER_ID));
        given(leaderboardCachePort.getOrLoad(eq("rank:leaderboard:ALL:-:20"), eq(LeaderboardPageSnapshot.class),
                any())).willReturn(cached);

        LeaderboardResponse response = getLeaderboardService.getLeaderboard(VIEWER_ID, null, null, 20);

        assertThat(response.rows()).isEqualTo(cached.rows());
        then(leaderboardLoader).should(never()).loadPage(any(), any(), any(), eq(20));
    }

    @Test
    @DisplayName("첫 페이지 캐시 미스면 loader 로 페이지를 읽는다")
    @SuppressWarnings("unchecked")
    void shouldLoadPageThroughCache_whenFirstPageMissed() {
        given(leaderboardLoader.loadView(VIEWER_ID, LeaderboardScope.ALL)).willReturn(view(Set.of()));
        LeaderboardPageSnapshot loaded = snapshot(row(OTHER_ID));
        given(leaderboardLoader.loadPage(eq(POPULATION), eq(null), any(LeaderboardCursor.class), eq(20)))
                .willReturn(loaded);
        given(leaderboardCachePort.getOrLoad(anyString(), eq(LeaderboardPageSnapshot.class), any()))
                .willAnswer(invocation -> ((Supplier<LeaderboardPageSnapshot>) invocation.getArgument(2)).get());

        LeaderboardResponse response = getLeaderboardService.getLeaderboard(VIEWER_ID, null, null, 20);

        assertThat(response.rows()).isEqualTo(loaded.rows());
    }

    @Test
    @DisplayName("다음 페이지는 캐시를 거치지 않는다")
    void shouldBypassCache_whenNotFirstPage() {
        given(leaderboardLoader.loadView(VIEWER_ID, LeaderboardScope.ALL)).willReturn(view(Set.of()));
        given(leaderboardLoader.loadPage(eq(POPULATION), eq(null), any(LeaderboardCursor.class), eq(20)))
                .willReturn(snapshot());

        getLeaderboardService.getLeaderboard(VIEWER_ID, null, LeaderboardCursor.encode(new BigDecimal("900"), 5L),
                20);

        then(leaderboardCachePort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("캐시한 행이어도 요청자의 차단 목록으로 가린다")
    void shouldMaskBlockedRows_evenWhenCached() {
        given(leaderboardLoader.loadView(VIEWER_ID, LeaderboardScope.ALL)).willReturn(view(Set.of(BLOCKED_ID)));
        given(leaderboardCachePort.getOrLoad(anyString(), eq(LeaderboardPageSnapshot.class), any()))
                .willReturn(snapshot(row(BLOCKED_ID), row(OTHER_ID)));

        LeaderboardResponse response = getLeaderboardService.getLeaderboard(VIEWER_ID, null, null, 20);

        assertThat(response.rows().get(0)).isEqualTo(row(BLOCKED_ID).masked());
        assertThat(response.rows().get(1)).isEqualTo(row(OTHER_ID));
    }

    private static LeaderboardView view(Set<Long> blocked) {
        return new LeaderboardView(POPULATION, null, null, blocked);
    }

    private static LeaderboardPageSnapshot snapshot(LeaderboardRowResponse... rows) {
        return new LeaderboardPageSnapshot(List.of(rows), null, false, rows.length);
    }

    private static LeaderboardRowResponse row(Long userId) {
        return new LeaderboardRowResponse(1L, userId, "nick" + userId, null, null, null,
                LeaderboardRatingResponse.of(new BigDecimal("900"), 10), false);
    }
}
