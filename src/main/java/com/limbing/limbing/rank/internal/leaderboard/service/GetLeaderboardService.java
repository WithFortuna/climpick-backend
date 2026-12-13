package com.limbing.limbing.rank.internal.leaderboard.service;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardPageSnapshot;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardRowResponse;
import com.limbing.limbing.rank.internal.leaderboard.dto.LeaderboardScope;
import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardLoader.LeaderboardView;
import com.limbing.limbing.rank.internal.tier.TierBand;
import com.limbing.limbing.rank.internal.util.LeaderboardCursor;

import lombok.RequiredArgsConstructor;

/**
 * 리더보드 목록 (RANK-003).
 *
 * <p>순위는 {@code rank_user_ratings.rating_score} 저장값을 그대로 정렬해 조회 시점에 매기며 저장하지 않는다.
 * 모집단과 신원은 user 모듈의 PUBLIC API 로만 묻는다 — rank 는 user 의 엔티티를 조인하지 않는다.
 *
 * <p>[트랜잭션을 열지 않는다] 첫 페이지 캐시(Redis)를 여기서 다루기 때문이다. DB 읽기는 {@link LeaderboardLoader} 가
 * 단계별 짧은 트랜잭션으로 하고, 캐시 조회·저장은 트랜잭션 밖에서 일어난다. 그 사이 커넥션을 쥐지 않는 것은
 * OSIV 가 꺼져 있을 때다({@link LeaderboardLoader} 참고).
 */
@Service
@RequiredArgsConstructor
class GetLeaderboardService implements GetLeaderboardUseCase {

    private static final int MIN_SIZE = 1;
    private static final int MAX_SIZE = 50;
    private static final String CACHE_KEY_PREFIX = "rank:leaderboard:";
    private static final String ALL_TIERS = "-";

    private final LeaderboardLoader leaderboardLoader;
    private final LeaderboardCachePort leaderboardCachePort;

    @Override
    public LeaderboardResponse getLeaderboard(Long viewerId, String scope, String cursor, int size) {
        LeaderboardScope leaderboardScope = LeaderboardScope.parse(scope);
        int pageSize = Math.min(MAX_SIZE, Math.max(MIN_SIZE, size));
        LeaderboardCursor decodedCursor = LeaderboardCursor.decode(cursor).orElseGet(LeaderboardCursor::first);

        LeaderboardView view = leaderboardLoader.loadView(viewerId, leaderboardScope);
        LeaderboardPageSnapshot page = decodedCursor.isFirst()
                ? leaderboardCachePort.getOrLoad(cacheKey(leaderboardScope, view.tierBand(), pageSize),
                        LeaderboardPageSnapshot.class,
                        () -> leaderboardLoader.loadPage(view.population(), view.tierBand(), decodedCursor, pageSize))
                : leaderboardLoader.loadPage(view.population(), view.tierBand(), decodedCursor, pageSize);

        return new LeaderboardResponse(view.me(), maskBlocked(viewerId, view.blockedUserIds(), page.rows()),
                page.nextCursor(), page.hasNext(), page.total());
    }

    /** 첫 페이지는 전체 1개, 같은 랭크대는 티어별로 캐시한다(RANK-003 ⑧). 크기가 다르면 다른 페이지다. */
    private static String cacheKey(LeaderboardScope scope, TierBand tierBand, int pageSize) {
        String tier = tierBand == null ? ALL_TIERS : tierBand.tier().name();
        return CACHE_KEY_PREFIX + scope.name() + ":" + tier + ":" + pageSize;
    }

    /** 내 행은 가리지 않는다 — 차단 목록에 내가 들어갈 일은 없지만 캐시한 행을 그대로 쓰는 경로라 명시한다. */
    private static List<LeaderboardRowResponse> maskBlocked(Long viewerId, Set<Long> blocked,
            List<LeaderboardRowResponse> rows) {
        if (rows.isEmpty() || blocked.isEmpty()) {
            return rows;
        }
        return rows.stream()
                .map(row -> blocked.contains(row.userId()) && !row.userId().equals(viewerId) ? row.masked() : row)
                .toList();
    }
}
