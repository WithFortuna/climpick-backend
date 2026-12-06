package com.limbing.limbing.rank.internal.segment.repository;

import static com.limbing.limbing.record.internal.domain.QRecord.record;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.record.internal.domain.ClimbResult;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
class SegmentBoardQueryRepositoryImpl implements SegmentBoardQueryRepository {

    private final JPAQueryFactory queryFactory;

    @Override
    public List<UserDifficultyCompletionRow> countCompletionsByUserAndDifficulty(Long gymId, ClimbDateWindow period) {
        return queryFactory
                .select(Projections.constructor(UserDifficultyCompletionRow.class,
                        record.userId, record.gymDifficultyId, record.count()))
                .from(record)
                .where(segmentPopulation(gymId, period),
                        record.climbResult.eq(ClimbResult.SUCCESS))
                .groupBy(record.userId, record.gymDifficultyId)
                .fetch();
    }

    @Override
    public List<UserCompletionRow> countCompletionsByUser(Long gymId, ClimbDateWindow period, Long gymDifficultyId) {
        return queryFactory
                .select(Projections.constructor(UserCompletionRow.class,
                        record.userId, record.count(), record.climbDate.max()))
                .from(record)
                .where(segmentPopulation(gymId, period),
                        record.climbResult.eq(ClimbResult.SUCCESS),
                        record.gymDifficultyId.eq(gymDifficultyId))
                .groupBy(record.userId)
                .fetch();
    }

    @Override
    public List<Long> findCompletedDifficultyIds(Long gymId, ClimbDateWindow period, Long userId) {
        return queryFactory
                .select(record.gymDifficultyId)
                .distinct()
                .from(record)
                .where(segmentPopulation(gymId, period),
                        record.userId.eq(userId),
                        record.climbResult.eq(ClimbResult.SUCCESS),
                        record.gymDifficultyId.isNotNull())
                .fetch();
    }

    @Override
    public List<UserVisitRow> summarizeVisitsByUser(Long gymId, ClimbDateWindow period) {
        return queryFactory
                .select(Projections.constructor(UserVisitRow.class,
                        record.userId,
                        record.climbDate.countDistinct(),
                        new CaseBuilder().when(record.climbResult.eq(ClimbResult.SUCCESS)).then(1L).otherwise(0L)
                                .sum()))
                .from(record)
                .where(segmentPopulation(gymId, period))
                .groupBy(record.userId)
                .fetch();
    }

    /**
     * 10.1 ① 대전제 — 보드가 세는 기록은 전부 영상 있는 기록이다. 완등 여부는 보드마다 달라 여기서 묻지 않는다
     * (Pace Pusher 방문 일수는 실패 기록도 센다).
     */
    private BooleanExpression segmentPopulation(Long gymId, ClimbDateWindow period) {
        return record.status.eq(RecordStatus.COMPLETED)
                .and(record.deletedAt.isNull())
                .and(record.s3VideoInfo.url.isNotNull())
                .and(record.gymId.eq(gymId))
                .and(record.climbDate.goe(period.startInclusive()))
                .and(record.climbDate.lt(period.endExclusive()));
    }
}
