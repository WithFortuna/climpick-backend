package com.limbing.limbing.rank.internal.lookback.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailRequest;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackHighestDifficultyResponse;
import com.limbing.limbing.rank.internal.lookback.service.LookbackSampleReader.MySample;
import com.limbing.limbing.rank.internal.util.RecordDateCursor;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 톺아보기 내 점수 상세 조회 (RANK-004 ⑦).
 *
 * <p>트랜잭션을 열지 않는다 — 순위 캐시(Redis)를 트랜잭션 밖에서 다루기 위해서다. DB 읽기는 협력 객체
 * ({@link LookbackCriteriaResolver}, {@link LookbackSampleReader}, {@link LookbackRankingCalculator})가 메서드마다
 * 읽기 전용 트랜잭션으로 한다.
 */
@Service
@RequiredArgsConstructor
public class LookbackDetailQueryService {

    private static final Comparator<MySample> NEWEST_FIRST = Comparator
            .comparing((MySample sample) -> sample.row().climbDate())
            .thenComparing(sample -> sample.row().recordId())
            .reversed();

    private final LookbackCriteriaResolver lookbackCriteriaResolver;
    private final LookbackRankingCache lookbackRankingCache;
    private final LookbackRankingCalculator lookbackRankingCalculator;
    private final LookbackSampleReader lookbackSampleReader;

    public LookbackDetailResponse getMyDetail(Long viewerId, LookbackDetailRequest request) {
        LookbackTrendUnit unit = LookbackTrendUnit.parse(request.unit());
        LookbackCriteria criteria = lookbackCriteriaResolver.resolve(viewerId, request);

        // 추이·기록은 내 표본만 본다. 전체 기간이어도 모집단 집계를 다시 훑지 않는다.
        List<MySample> samples = lookbackSampleReader.mySamples(viewerId, criteria.period());
        SampleTotal total = samples.stream()
                .map(sample -> SampleTotal.of(sample.standard().scoreValue(), 1))
                .reduce(SampleTotal.EMPTY, SampleTotal::plus);
        LookbackStanding standing = lookbackRankingCalculator.standingOf(criteria,
                lookbackRankingCache.rankingOf(criteria), () -> total);

        Map<LocalDate, Long> scoreByDate = samples.stream().collect(Collectors.groupingBy(
                sample -> sample.row().climbDate(), TreeMap::new,
                Collectors.summingLong(sample -> sample.standard().scoreValue())));
        int visitedGymCount = (int) samples.stream().map(sample -> sample.row().gymId()).distinct().count();

        RecordDateCursor cursor = RecordDateCursor.decode(request.cursor());
        int size = LookbackPageSize.resolve(request.size());
        List<MySample> window = samples.stream()
                .sorted(NEWEST_FIRST)
                .filter(sample -> cursor.precedes(sample.row().climbDate(), sample.row().recordId()))
                .limit(size + 1L)
                .toList();
        boolean hasNext = window.size() > size;
        List<MySample> page = hasNext ? window.subList(0, size) : window;
        String nextCursor = hasNext
                ? RecordDateCursor.encode(page.getLast().row().climbDate(), page.getLast().row().recordId())
                : null;

        return new LookbackDetailResponse(
                standing.ratingResponse(),
                standing.rank(),
                standing.excludedReason(),
                total.sampleCount(),
                highestDifficulty(samples),
                visitedGymCount,
                LookbackTrend.build(unit, scoreByDate),
                lookbackSampleReader.records(page),
                nextCursor,
                hasNext);
    }

    private static LookbackHighestDifficultyResponse highestDifficulty(List<MySample> samples) {
        return samples.stream()
                .map(MySample::standard)
                .max(Comparator.comparingInt(StandardDifficultyInfo::scoreValue)
                        .thenComparing(StandardDifficultyInfo::standardDifficultyId))
                .map(standard -> new LookbackHighestDifficultyResponse(standard.standardDifficultyId(),
                        standard.name()))
                .orElse(null);
    }
}
