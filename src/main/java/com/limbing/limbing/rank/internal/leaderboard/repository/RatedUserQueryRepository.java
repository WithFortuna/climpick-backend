package com.limbing.limbing.rank.internal.leaderboard.repository;

import static com.limbing.limbing.rank.internal.rating.repository.QUserRatingJpaEntity.userRatingJpaEntity;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.limbing.limbing.rank.internal.leaderboard.service.LeaderboardEntry;
import com.limbing.limbing.rank.internal.leaderboard.service.LoadRatedUserPort;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 리더보드(RANK-003) 모집단 후보 조회. rank 가 소유한 {@code rank_user_ratings} 만 읽는다. */
@Repository
@RequiredArgsConstructor
class RatedUserQueryRepository implements LoadRatedUserPort {

    private static final int MIN_RATING_SAMPLE_COUNT = 1;

    private final JPAQueryFactory queryFactory;

    @Override
    public List<LeaderboardEntry> findAllRated() {
        return queryFactory
                .select(userRatingJpaEntity.userId, userRatingJpaEntity.ratingScore,
                        userRatingJpaEntity.ratingSampleCount)
                .from(userRatingJpaEntity)
                .where(userRatingJpaEntity.ratingScore.isNotNull(),
                        userRatingJpaEntity.ratingSampleCount.goe(MIN_RATING_SAMPLE_COUNT))
                .orderBy(userRatingJpaEntity.ratingScore.desc(), userRatingJpaEntity.userId.asc())
                .fetch()
                .stream()
                .map(RatedUserQueryRepository::toEntry)
                .toList();
    }

    @Override
    public List<LeaderboardEntry> findRatedAbove(BigDecimal ratingScore, BigDecimal afterScore, Long afterUserId,
                                                 int limit) {
        return queryFactory
                .select(userRatingJpaEntity.userId, userRatingJpaEntity.ratingScore,
                        userRatingJpaEntity.ratingSampleCount)
                .from(userRatingJpaEntity)
                .where(userRatingJpaEntity.ratingScore.isNotNull(),
                        userRatingJpaEntity.ratingSampleCount.goe(MIN_RATING_SAMPLE_COUNT),
                        userRatingJpaEntity.ratingScore.gt(ratingScore),
                        after(afterScore, afterUserId))
                .orderBy(userRatingJpaEntity.ratingScore.desc(), userRatingJpaEntity.userId.asc())
                .limit(limit)
                .fetch()
                .stream()
                .map(RatedUserQueryRepository::toEntry)
                .toList();
    }

    /** 키셋 {@code (rating_score DESC, user_id ASC)} 에서 커서 행보다 뒤 — 점수가 낮거나, 같은 점수에서 ID 가 크다. */
    private static BooleanExpression after(BigDecimal afterScore, Long afterUserId) {
        if (afterScore == null || afterUserId == null) {
            return null;
        }
        return userRatingJpaEntity.ratingScore.lt(afterScore)
                .or(userRatingJpaEntity.ratingScore.eq(afterScore).and(userRatingJpaEntity.userId.gt(afterUserId)));
    }

    private static LeaderboardEntry toEntry(Tuple row) {
        return new LeaderboardEntry(
                row.get(userRatingJpaEntity.userId),
                row.get(userRatingJpaEntity.ratingScore),
                valueOf(row.get(userRatingJpaEntity.ratingSampleCount)));
    }

    private static int valueOf(Integer value) {
        return value == null ? 0 : value;
    }
}
