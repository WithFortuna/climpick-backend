package com.limbing.limbing.rank.internal.rating.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.rating.domain.RatingFormula;
import com.limbing.limbing.rank.internal.rating.domain.RatingSample;
import com.limbing.limbing.rank.internal.rating.repository.RatingQueryRepository;
import com.limbing.limbing.rank.internal.rating.repository.RatingRecordRow;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 한 사용자의 레이팅을 6 개월 창 전체에서 다시 계산한다 (USER-003 ⑱ⓐ).
 *
 * <p>증분 갱신이 불가능해 매번 통째로 계산한다 — 새 완등 1 건이 상위 200 개에 진입하는지, 진입하면
 * 무엇이 밀려나는지 알아야 값이 정해지기 때문이다.
 *
 * <p>[표본은 기록 1 건이다] {@code problem_id} 는 분류 조합(섹터·난이도·홀드 색)으로 find-or-create 되는
 * 문제라 같은 조합의 서로 다른 문제를 구분하지 못한다. 문제 단위로 접으면 실제로 두 문제를 깬 사용자의
 * 볼륨 항 n 과 상위 200 표본이 과소 집계되므로(#203) 접지 않는다. 같은 영상을 반복 업로드해도 각각
 * 표본이 되는 부작용은 감수한다. 루트 단위 문제 식별이 가능해지면 여기서 고유 문제 단위를 재도입한다.
 */
@Component
@RequiredArgsConstructor
public class RatingCalculator {

    private final RatingQueryRepository ratingQueryRepository;
    private final StandardDifficultyApi standardDifficultyApi;
    private final UserApi userApi;

    /** 6 개월 창 스캔이라 짧은 읽기 트랜잭션으로 감싼다. */
    @Transactional(readOnly = true)
    public UserRating calculate(Long userId) {
        SampleSelection selection = select(userId);
        if (selection.rowsEmpty()) {
            return UserRating.unavailable(List.of());
        }
        List<RatingSample> samples = selection.samples();
        if (samples.isEmpty()) {
            return UserRating.unavailable(selection.unmappedGymIds());
        }

        long topScoreSum = samples.stream()
                .limit(RatingFormula.MAX_SAMPLE_SIZE)
                .mapToLong(RatingSample::scoreValue)
                .sum();
        int completedRecordCount = samples.size();
        return new UserRating(
                RatingFormula.calculate(topScoreSum, completedRecordCount),
                Math.min(completedRecordCount, RatingFormula.MAX_SAMPLE_SIZE),
                completedRecordCount,
                selection.unmappedGymIds());
    }

    /**
     * 레이팅이 쓰는 창 안의 표본 전부를 선택 순서({@code score DESC → climb_date DESC → record_id DESC})로 돌려준다.
     * 앞의 {@link RatingFormula#MAX_SAMPLE_SIZE} 개가 1 항에 들어간 표본이다.
     *
     * <p>리더보드 내 점수 상세(RANK-003 ⑤)가 쓴다. 선택 규칙을 복제하지 않고 여기서 함께 쓰는 이유는 두 화면이
     * 다른 표본을 보이면 결함이기 때문이다. 트랜잭션은 호출자의 읽기 트랜잭션에 기댄다.
     */
    public List<RatingSample> rankedSamples(Long userId) {
        return select(userId).samples();
    }

    /**
     * 기준일마다 그 날로 끝나는 6 개월 창의 레이팅을 다시 계산해 기준일 순서대로 돌려준다. 그 창에 표본이 없으면
     * 그 자리는 {@code null} 이다.
     *
     * <p>리더보드 내 점수 상세의 월별 추이(RANK-003 ⑤)가 쓴다. 가장 이른 창부터 한 번만 읽고 창마다 메모리에서
     * 자른다. 과거 시점의 저장값이 아니라 지금의 기록·난이도 매핑으로 다시 계산한 값이다. 트랜잭션은 호출자의 읽기
     * 트랜잭션에 기댄다.
     */
    public List<BigDecimal> ratingsAsOf(Long userId, List<LocalDate> asOfDates) {
        if (asOfDates.isEmpty()) {
            return List.of();
        }
        LocalDate earliestWindowStart = Collections.min(asOfDates).minusMonths(RatingFormula.WINDOW_MONTHS);
        List<RatingSample> samples = select(userId, earliestWindowStart).samples();
        return asOfDates.stream()
                .map(asOf -> ratingAsOf(samples, asOf))
                .toList();
    }

    /** @param samples 선택 순서로 정렬된 표본이라 창으로 걸러도 순서가 유지돼 앞의 200 개가 곧 1 항이다 */
    private static BigDecimal ratingAsOf(List<RatingSample> samples, LocalDate asOf) {
        LocalDate windowStart = asOf.minusMonths(RatingFormula.WINDOW_MONTHS);
        List<RatingSample> inWindow = samples.stream()
                .filter(sample -> !sample.climbDate().isBefore(windowStart) && !sample.climbDate().isAfter(asOf))
                .toList();
        if (inWindow.isEmpty()) {
            return null;
        }
        long topScoreSum = inWindow.stream()
                .limit(RatingFormula.MAX_SAMPLE_SIZE)
                .mapToLong(RatingSample::scoreValue)
                .sum();
        return RatingFormula.calculate(topScoreSum, inWindow.size());
    }

    private SampleSelection select(Long userId) {
        // climb_date 는 사용자가 자기 시간대로 입력한 날짜라, 창의 "오늘"도 그 사용자의
        // 시간대로 정해야 JVM 기본 TZ(UTC)와 무관하게 하루 경계가 일치한다.
        return select(userId,
                LocalDate.now(userApi.getTimeZone(userId)).minusMonths(RatingFormula.WINDOW_MONTHS));
    }

    private SampleSelection select(Long userId, LocalDate windowStart) {
        List<RatingRecordRow> rows = ratingQueryRepository.findCompletedWithVideoSince(userId, windowStart);
        if (rows.isEmpty()) {
            return new SampleSelection(true, List.of(), List.of());
        }
        Map<Long, StandardDifficultyInfo> mappedDifficulties = resolveMappedDifficulties(rows);
        return new SampleSelection(false, rankSamples(rows, mappedDifficulties),
                collectUnmappedGymIds(rows, mappedDifficulties));
    }

    /**
     * 미매핑 난이도의 기록이 속한 암장을 모은다. 레이팅과 같은 행·같은 환산 결과에서 뽑으므로
     * "미매핑 기록이 있다"는 판정과 목록이 어긋나지 않는다. 정렬해 두어 재계산마다 저장 순서가 같다.
     */
    private List<Long> collectUnmappedGymIds(List<RatingRecordRow> rows,
            Map<Long, StandardDifficultyInfo> mappedDifficulties) {
        return rows.stream()
                .filter(row -> !mappedDifficulties.containsKey(row.gymDifficultyId()))
                .map(RatingRecordRow::gymId)
                .distinct()
                .sorted()
                .toList();
    }

    /**
     * 짐 난이도 → 통합 난이도. 결과 맵에 없거나 {@link Optional#empty()} 면 미매핑이라 제외한다 —
     * 통합 난이도 축의 순서가 없어 상위 200 개를 고를 수 없기 때문이다.
     */
    private Map<Long, StandardDifficultyInfo> resolveMappedDifficulties(List<RatingRecordRow> rows) {
        Set<Long> gymDifficultyIds = rows.stream()
                .map(RatingRecordRow::gymDifficultyId)
                .collect(Collectors.toSet());
        return standardDifficultyApi.getStandardDifficulties(gymDifficultyIds).entrySet().stream()
                .filter(entry -> entry.getValue().isPresent())
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().get()));
    }

    /**
     * 점수 내림차순으로 세운다.
     *
     * <p>정렬 키에 {@code climbDate}·{@code recordId} 를 덧붙이는 이유: 200 번째 자리에 동점이 여럿이면
     * 누가 잘리는지가 비결정적이라 재계산할 때마다 값이 흔들린다.
     */
    private List<RatingSample> rankSamples(List<RatingRecordRow> rows,
            Map<Long, StandardDifficultyInfo> mappedDifficulties) {
        Comparator<RatingSample> ranking = Comparator
                .comparingInt(RatingSample::scoreValue).reversed()
                .thenComparing(Comparator.comparing(RatingSample::climbDate).reversed())
                .thenComparing(Comparator.comparingLong(RatingSample::recordId).reversed());

        return rows.stream()
                .filter(row -> mappedDifficulties.containsKey(row.gymDifficultyId()))
                .map(row -> new RatingSample(row.recordId(), row.gymId(), row.gymDifficultyId(), row.climbDate(),
                        mappedDifficulties.get(row.gymDifficultyId())))
                .sorted(ranking)
                .toList();
    }

    /** @param rowsEmpty 창 안에 영상 있는 완등이 하나도 없다(미매핑 암장 목록도 비어 있다) */
    private record SampleSelection(boolean rowsEmpty, List<RatingSample> samples, List<Long> unmappedGymIds) {
    }
}
