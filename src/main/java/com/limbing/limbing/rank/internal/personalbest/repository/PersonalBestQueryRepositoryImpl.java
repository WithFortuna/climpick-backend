package com.limbing.limbing.rank.internal.personalbest.repository;

import static com.limbing.limbing.record.internal.domain.QRecord.record;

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
class PersonalBestQueryRepositoryImpl implements PersonalBestQueryRepository {

    private final JPAQueryFactory queryFactory;

    /** 영상 목록이라 영상 없는 기록은 넣지 않는다 — 재생할 수 없는 카드를 만들지 않는다(RECORD-001 ⑮). */
    @Override
    public List<PersonalBestRecordRow> findVideoCompletions(Long userId, Long gymId, ClimbDateWindow window) {
        return queryFactory
                .select(Projections.constructor(PersonalBestRecordRow.class,
                        record.id, record.gymId, record.gymDifficultyId, record.gymHoldColorId, record.climbDate,
                        record.s3VideoInfo.url, record.thumbnailUrl, record.content))
                .from(record)
                .where(record.userId.eq(userId),
                        gymIdEq(gymId),
                        record.status.eq(RecordStatus.COMPLETED),
                        record.climbResult.eq(ClimbResult.SUCCESS),
                        record.deletedAt.isNull(),
                        record.s3VideoInfo.url.isNotNull(),
                        record.climbDate.goe(window.startInclusive()),
                        record.climbDate.lt(window.endExclusive()))
                .fetch();
    }

    @Override
    public List<PersonalBestRecordRow> findAllVideoCompletions(Long userId) {
        return queryFactory
                .select(Projections.constructor(PersonalBestRecordRow.class,
                        record.id, record.gymId, record.gymDifficultyId, record.gymHoldColorId, record.climbDate,
                        record.s3VideoInfo.url, record.thumbnailUrl, record.content))
                .from(record)
                .where(record.userId.eq(userId),
                        record.status.eq(RecordStatus.COMPLETED),
                        record.climbResult.eq(ClimbResult.SUCCESS),
                        record.deletedAt.isNull(),
                        record.s3VideoInfo.url.isNotNull())
                .fetch();
    }

    /** 암장을 고르지 않으면 전체 암장이다. */
    private static BooleanExpression gymIdEq(Long gymId) {
        return gymId == null ? null : record.gymId.eq(gymId);
    }
}
