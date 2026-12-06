package com.limbing.limbing.rank.internal.gymvisit.repository;

import static com.limbing.limbing.record.internal.domain.QRecord.record;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.record.internal.domain.ClimbResult;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
class GymVisitQueryRepositoryImpl implements GymVisitQueryRepository {

    private final JPAQueryFactory queryFactory;

    /**
     * 모집단은 HISTORY-004 통계와 같다(완료·삭제 안 됨, 영상·완등 무관). 기록이 있으면 방문이라 영상 없는 기록·실패
     * 기록도 센다 — 같은 달의 통계 탭 "방문한 암장"과 수치가 같아야 한다(RANK-007 ⑥).
     */
    @Override
    public List<GymVisitRow> summarizeVisitsByGym(Long userId, ClimbDateWindow window) {
        return queryFactory
                .select(Projections.constructor(GymVisitRow.class,
                        record.gymId,
                        record.climbDate.countDistinct(),
                        new CaseBuilder().when(record.climbResult.eq(ClimbResult.SUCCESS)).then(1L).otherwise(0L)
                                .sum()))
                .from(record)
                .where(record.userId.eq(userId),
                        record.status.eq(RecordStatus.COMPLETED),
                        record.deletedAt.isNull(),
                        record.climbDate.goe(window.startInclusive()),
                        record.climbDate.lt(window.endExclusive()))
                .groupBy(record.gymId)
                .fetch();
    }
}
