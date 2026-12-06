package com.limbing.limbing.rank.internal.lookback.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.DifficultyNaming;
import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailRequest;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackDetailResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackHighestDifficultyResponse;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackRecordResponse;
import com.limbing.limbing.rank.internal.lookback.repository.LookbackQueryRepository;
import com.limbing.limbing.rank.internal.lookback.repository.LookbackSampleRow;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.RecordDateCursor;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 톺아보기 내 점수 상세 조회 (RANK-004 ⑦). */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class LookbackDetailQueryService {

    private static final Comparator<MySample> NEWEST_FIRST = Comparator
            .comparing((MySample sample) -> sample.row().climbDate())
            .thenComparing(sample -> sample.row().recordId())
            .reversed();

    private final LookbackCriteriaResolver lookbackCriteriaResolver;
    private final LookbackRankingCalculator lookbackRankingCalculator;
    private final LookbackQueryRepository lookbackQueryRepository;
    private final StandardDifficultyApi standardDifficultyApi;
    private final ClassificationApi classificationApi;

    public LookbackDetailResponse getMyDetail(Long viewerId, LookbackDetailRequest request) {
        LookbackTrendUnit unit = LookbackTrendUnit.parse(request.unit());
        LookbackCriteria criteria = lookbackCriteriaResolver.resolve(viewerId, request);

        // 추이·기록은 내 표본만 본다. 전체 기간이어도 모집단 집계를 다시 훑지 않는다.
        List<MySample> samples = mySamples(viewerId, criteria.period());
        SampleTotal total = samples.stream()
                .map(sample -> SampleTotal.of(sample.standard().scoreValue(), 1))
                .reduce(SampleTotal.EMPTY, SampleTotal::plus);
        LookbackStanding standing = lookbackRankingCalculator.standingOf(criteria,
                lookbackRankingCalculator.rankingOf(criteria), () -> total);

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
                records(page),
                nextCursor,
                hasNext);
    }

    /** 통합 난이도에 매핑된 표본만. 미매핑 난이도는 배점이 없어 레이팅·추이·목록 어디에도 싣지 않는다. */
    private List<MySample> mySamples(Long userId, ClimbDateWindow period) {
        List<LookbackSampleRow> rows = lookbackQueryRepository.findSamples(userId, period);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Optional<StandardDifficultyInfo>> standards = standardDifficultyApi.getStandardDifficulties(
                rows.stream().map(LookbackSampleRow::gymDifficultyId).distinct().toList());
        return rows.stream()
                .flatMap(row -> standards.getOrDefault(row.gymDifficultyId(), Optional.empty()).stream()
                        .map(standard -> new MySample(row, standard)))
                .toList();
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

    private List<LookbackRecordResponse> records(List<MySample> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<Long, String> gymNames = classificationApi.getGymNames(
                page.stream().map(sample -> sample.row().gymId()).distinct().toList());
        Map<Long, DifficultyNaming> difficultyNamings = classificationApi.getGymDifficultyNamings(
                page.stream().map(sample -> sample.row().gymDifficultyId()).distinct().toList());
        return page.stream()
                .map(sample -> {
                    LookbackSampleRow row = sample.row();
                    DifficultyNaming naming = difficultyNamings.get(row.gymDifficultyId());
                    return new LookbackRecordResponse(row.recordId(), row.thumbnailUrl(), row.gymId(),
                            gymNames.get(row.gymId()), naming == null ? null : naming.name(), row.climbDate(),
                            sample.standard().scoreValue());
                })
                .toList();
    }

    private record MySample(LookbackSampleRow row, StandardDifficultyInfo standard) {
    }
}
