package com.limbing.limbing.rank.internal.lookback.repository;

import static com.limbing.limbing.record.internal.domain.QRecord.record;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.record.internal.domain.ClimbResult;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
class LookbackQueryRepositoryImpl implements LookbackQueryRepository {

    private final JPAQueryFactory queryFactory;

    @Override
    public List<UserDifficultyCountRow> countSamplesByUserAndDifficulty(ClimbDateWindow period,
            Collection<Long> userIds) {
        return queryFactory
                .select(Projections.constructor(UserDifficultyCountRow.class,
                        record.userId, record.gymDifficultyId, record.count()))
                .from(record)
                .where(ratingSample(),
                        withinPeriod(period),
                        userIds == null ? null : record.userId.in(userIds))
                .groupBy(record.userId, record.gymDifficultyId)
                .fetch();
    }

    @Override
    public List<LookbackSampleRow> findSamples(Long userId, ClimbDateWindow period) {
        return queryFactory
                .select(Projections.constructor(LookbackSampleRow.class,
                        record.id, record.gymId, record.gymDifficultyId, record.climbDate, record.thumbnailUrl))
                .from(record)
                .where(ratingSample(), withinPeriod(period), record.userId.eq(userId))
                .fetch();
    }

    /**
     * 레이팅 표본(10.1 ①): 영상 있는 완등이며 통합 난이도로 환산할 수 있는 난이도가 붙은 기록.
     * {@code RatingQueryRepositoryImpl.ratingPopulation()} 과 같은 조건이다. 미매핑 난이도는
     * {@code gym_difficulties} 조인이 모듈 경계에 막혀 여기서 거를 수 없고 서비스가 gym API 로 판정한다.
     */
    private BooleanExpression ratingSample() {
        return record.status.eq(RecordStatus.COMPLETED)
                .and(record.deletedAt.isNull())
                .and(record.s3VideoInfo.url.isNotNull())
                .and(record.climbResult.eq(ClimbResult.SUCCESS))
                .and(record.gymDifficultyId.isNotNull())
                .and(record.climbDate.isNotNull());
    }

    private BooleanExpression withinPeriod(ClimbDateWindow period) {
        BooleanExpression lower = period.startInclusive() == null ? null
                : record.climbDate.goe(period.startInclusive());
        BooleanExpression upper = period.endExclusive() == null ? null
                : record.climbDate.lt(period.endExclusive());
        if (lower == null) {
            return upper;
        }
        return upper == null ? lower : lower.and(upper);
    }
}
