package com.limbing.limbing.rank.internal.leaderboard.repository;

import static com.limbing.limbing.record.internal.domain.QRecord.record;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Repository;

import com.querydsl.core.Tuple;
import com.querydsl.jpa.impl.JPAQueryFactory;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
class RecordThumbnailQueryRepositoryImpl implements RecordThumbnailQueryRepository {

    private final JPAQueryFactory queryFactory;

    @Override
    public Map<Long, String> findThumbnailUrls(Collection<Long> recordIds) {
        if (recordIds.isEmpty()) {
            return Map.of();
        }
        return queryFactory
                .select(record.id, record.thumbnailUrl)
                .from(record)
                .where(record.id.in(recordIds), record.thumbnailUrl.isNotNull())
                .fetch()
                .stream()
                .collect(Collectors.toMap(tuple -> tuple.get(record.id), tuple -> tuple.get(record.thumbnailUrl)));
    }
}
