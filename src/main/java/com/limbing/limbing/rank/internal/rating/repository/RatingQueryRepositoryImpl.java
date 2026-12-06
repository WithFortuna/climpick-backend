package com.limbing.limbing.rank.internal.rating.repository;

import static com.limbing.limbing.record.internal.domain.QRecord.record;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.limbing.limbing.rank.internal.rating.RatingRecordRow;
import com.limbing.limbing.record.internal.domain.ClimbResult;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
class RatingQueryRepositoryImpl implements RatingQueryRepository {

    private final JPAQueryFactory queryFactory;

    @Override
    public List<RatingRecordRow> findCompletedWithVideoSince(Long userId, LocalDate from) {
        return queryFactory
                .select(Projections.constructor(RatingRecordRow.class,
                        record.id, record.gymId, record.gymDifficultyId, record.climbDate))
                .from(record)
                .where(ratingPopulation(),
                        record.userId.eq(userId),
                        record.climbDate.goe(from))
                .fetch();
    }

    @Override
    public List<Long> findUserIdsWithRecordsBetween(LocalDate from, LocalDate to) {
        return queryFactory
                .select(record.userId)
                .distinct()
                .from(record)
                .where(ratingPopulation(), record.climbDate.between(from, to))
                .fetch();
    }

    @Override
    public List<Long> findUserIdsByGymDifficultySince(Long gymDifficultyId, LocalDate from) {
        return queryFactory
                .select(record.userId)
                .distinct()
                .from(record)
                .where(ratingPopulation(),
                        record.gymDifficultyId.eq(gymDifficultyId),
                        record.climbDate.goe(from))
                .fetch();
    }

    /**
     * 통계 모집단({@code COMPLETED && !deleted})에 <b>영상 보유와 완등</b>이 더 붙는다.
     * {@code Record.isPublished()} 와 조건이 겹치지만 그쪽은 완등 여부를 묻지 않으므로 재사용하지 않는다.
     *
     * <p>{@code gymDifficultyId} 가 NULL 인 '난이도 미입력' 행은 통합 난이도로 환산할 수 없어 미리 뺀다.
     * 짐 난이도는 있으나 통합 난이도에 매핑되지 않은 '미매핑' 행은 여기서 걸러낼 수 없고
     * ({@code gym_difficulties} 조인이 모듈 경계에 막힌다) 서비스가 gym API 응답으로 판별한다.
     */
    private BooleanExpression ratingPopulation() {
        return record.status.eq(RecordStatus.COMPLETED)
                .and(record.deletedAt.isNull())
                .and(record.s3VideoInfo.url.isNotNull())
                .and(record.climbResult.eq(ClimbResult.SUCCESS))
                .and(record.gymDifficultyId.isNotNull())
                .and(record.climbDate.isNotNull());
    }
}
