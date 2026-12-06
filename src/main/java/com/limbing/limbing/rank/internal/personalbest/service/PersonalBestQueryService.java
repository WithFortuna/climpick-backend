package com.limbing.limbing.rank.internal.personalbest.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.GymApi;
import com.limbing.limbing.gym.GymDifficultyInfo;
import com.limbing.limbing.gym.GymDifficultySummary;
import com.limbing.limbing.gym.GymInfo;
import com.limbing.limbing.gym.HoldColorNaming;
import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestChipResponse;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestDifficultyResponse;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestGymResponse;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestRecordResponse;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestRequest;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestResponse;
import com.limbing.limbing.rank.internal.personalbest.dto.PersonalBestSummaryResponse;
import com.limbing.limbing.rank.internal.personalbest.repository.PersonalBestQueryRepository;
import com.limbing.limbing.rank.internal.personalbest.repository.PersonalBestRecordRow;
import com.limbing.limbing.rank.internal.support.PersonalPeriodResponse;
import com.limbing.limbing.rank.internal.util.PersonalPeriod;
import com.limbing.limbing.rank.internal.util.RecordDateCursor;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] Personal Best — 암장별(생략하면 전체 암장) 내 영상 완등 기록 (RANK-006). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PersonalBestQueryService {

    static final int PAGE_SIZE = 30;

    private static final Comparator<PersonalBestRecordRow> NEWEST_FIRST = Comparator
            .comparing(PersonalBestRecordRow::climbDate).reversed()
            .thenComparing(Comparator.comparing(PersonalBestRecordRow::recordId).reversed());

    private final PersonalBestQueryRepository personalBestQueryRepository;
    private final GymApi gymApi;
    private final ClassificationApi classificationApi;
    private final StandardDifficultyApi standardDifficultyApi;
    private final UserApi userApi;

    /** 암장 검증을 기간 해석보다 먼저 한다 — 없는 암장이면 기간 파라미터와 무관하게 404 다(세그먼트 보드와 같다). */
    public PersonalBestResponse getPersonalBest(Long userId, PersonalBestRequest request) {
        GymInfo gym = request.gymId() == null ? null : requireActiveGym(request.gymId());
        PersonalPeriod period = PersonalPeriod.resolve(request.period(), request.year(), request.month(),
                LocalDate.now(userApi.getTimeZone(userId)));
        Population population = gym == null
                ? allGyms(userId, period, request)
                : oneGym(userId, period, gym, request);

        Map<Long, List<PersonalBestRecordRow>> rowsByChip = population.rows().stream()
                .filter(row -> population.chipOf(row) != null)
                .collect(Collectors.groupingBy(population::chipOf));
        List<PersonalBestRecordRow> selected = population.selectedChip() == null
                ? population.rows()
                : rowsByChip.getOrDefault(population.selectedChip(), List.of());

        List<PersonalBestRecordRow> fetched = pageOf(selected, RecordDateCursor.decode(request.cursor()));
        boolean hasNext = fetched.size() > PAGE_SIZE;
        List<PersonalBestRecordRow> page = hasNext ? fetched.subList(0, PAGE_SIZE) : fetched;
        String nextCursor = hasNext
                ? RecordDateCursor.encode(page.getLast().climbDate(), page.getLast().recordId())
                : null;

        return new PersonalBestResponse(
                gym == null ? null : PersonalBestGymResponse.from(gym),
                PersonalPeriodResponse.from(period),
                chips(population.difficulties(), rowsByChip),
                best(population, rowsByChip),
                selected.size(),
                toRecords(page, population.gyms()),
                nextCursor,
                hasNext);
    }

    /** 비활성 암장은 없는 암장과 같이 404 다 — {@code getGymInfos} 가 활성 암장만 내린다. */
    private GymInfo requireActiveGym(Long gymId) {
        GymInfo gym = gymApi.getGymInfos(List.of(gymId)).get(gymId);
        if (gym == null) {
            throw new BusinessException(RankErrorType.RANK_GYM_NOT_FOUND);
        }
        return gym;
    }

    /**
     * 암장을 고르면 칩 축은 Champion(RANK-005 ⑦)과 같은 그 암장의 확정된 난이도다. 검수 대기·비활성 난이도와 난이도
     * 미입력 기록은 칩이 없어 전체에만 나온다.
     */
    private Population oneGym(Long userId, PersonalPeriod period, GymInfo gym, PersonalBestRequest request) {
        if (request.standardDifficultyId() != null) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
        Map<Long, PersonalBestDifficultyResponse> axis = classificationApi.getConfirmedDifficulties(gym.gymId())
                .stream()
                .collect(Collectors.toMap(GymDifficultyInfo::gymDifficultyId,
                        info -> PersonalBestDifficultyResponse.of(info.gymDifficultyId(), info.naming(),
                                info.sortOrder())));
        if (request.gymDifficultyId() != null && !axis.containsKey(request.gymDifficultyId())) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
        List<PersonalBestRecordRow> rows = personalBestQueryRepository
                .findVideoCompletions(userId, gym.gymId(), period.window());
        Map<Long, Long> chipByGymDifficulty = axis.keySet().stream()
                .collect(Collectors.toMap(Function.identity(), Function.identity()));
        return new Population(Map.of(gym.gymId(), gym), rows, axis, chipByGymDifficulty, request.gymDifficultyId(),
                false);
    }

    /**
     * 전체 암장이면 칩 축은 통합 난이도다 — 암장마다 난이도 체계가 달라 암장을 넘나들며 비교할 수 있는 축은 통합 난이도뿐이다
     * (리더보드와 같다). 매핑 여부는 레이팅과 같이 난이도의 확정 여부를 보지 않는다. 미매핑·난이도 미입력 기록은 전체에만
     * 나온다. 비활성 암장의 기록은 뺀다 — 골라서 보면 404 인 암장이다(지도와 같다).
     */
    private Population allGyms(Long userId, PersonalPeriod period, PersonalBestRequest request) {
        if (request.gymDifficultyId() != null) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
        if (request.standardDifficultyId() != null && standardDifficultyApi
                .getStandardDifficultiesByIds(List.of(request.standardDifficultyId())).isEmpty()) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
        List<PersonalBestRecordRow> fetched = personalBestQueryRepository
                .findVideoCompletions(userId, null, period.window());
        Map<Long, GymInfo> gyms = gymApi.getGymInfos(fetched.stream()
                .map(PersonalBestRecordRow::gymId)
                .collect(Collectors.toSet()));
        List<PersonalBestRecordRow> rows = fetched.stream()
                .filter(row -> gyms.containsKey(row.gymId()))
                .toList();
        Map<Long, StandardDifficultyInfo> standardByGymDifficulty = mappedStandards(rows);
        Map<Long, Long> chipByGymDifficulty = standardByGymDifficulty.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().standardDifficultyId()));
        Map<Long, PersonalBestDifficultyResponse> axis = standardByGymDifficulty.values().stream()
                .collect(Collectors.toMap(StandardDifficultyInfo::standardDifficultyId,
                        PersonalBestDifficultyResponse::standard, (first, second) -> first));
        return new Population(gyms, rows, axis, chipByGymDifficulty, request.standardDifficultyId(), true);
    }

    private Map<Long, StandardDifficultyInfo> mappedStandards(List<PersonalBestRecordRow> rows) {
        Set<Long> gymDifficultyIds = rows.stream()
                .map(PersonalBestRecordRow::gymDifficultyId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (gymDifficultyIds.isEmpty()) {
            return Map.of();
        }
        return standardDifficultyApi.getStandardDifficulties(gymDifficultyIds).entrySet().stream()
                .filter(entry -> entry.getValue().isPresent())
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().orElseThrow()));
    }

    /** 칩은 선택한 칩과 무관하게 기간 내 전부다 — 칩으로 거른 목록에서 만들면 칩을 누르는 순간 다른 칩이 사라진다. */
    private static List<PersonalBestChipResponse> chips(Map<Long, PersonalBestDifficultyResponse> axis,
            Map<Long, List<PersonalBestRecordRow>> rowsByChip) {
        return rowsByChip.entrySet().stream()
                .map(entry -> PersonalBestChipResponse.of(axis.get(entry.getKey()), entry.getValue().size()))
                .sorted(Comparator.comparingInt(PersonalBestChipResponse::sortOrder)
                        .thenComparing(chip -> chip.gymDifficultyId() != null
                                ? chip.gymDifficultyId()
                                : chip.standardDifficultyId()))
                .toList();
    }

    /** 전체면 기간 내 최고 난이도다. 동률이면 최근 등반일이다. */
    private PersonalBestSummaryResponse best(Population population,
            Map<Long, List<PersonalBestRecordRow>> rowsByChip) {
        Map<Long, PersonalBestDifficultyResponse> axis = population.difficulties();
        Long selectedChip = population.selectedChip();
        if (selectedChip != null) {
            List<PersonalBestRecordRow> rows = rowsByChip.getOrDefault(selectedChip, List.of());
            return rows.isEmpty() ? null : new PersonalBestSummaryResponse(axis.get(selectedChip), rows.size());
        }
        if (rowsByChip.isEmpty()) {
            return null;
        }
        Function<Long, Integer> difficultyScale = population.standardAxis()
                ? id -> axis.get(id).sortOrder()
                : gymDifficultyScale(axis, rowsByChip.keySet());
        Comparator<Long> hardestFirst = Comparator.comparing(difficultyScale)
                .thenComparing(id -> latestClimbDate(rowsByChip.get(id)))
                .thenComparing(Comparator.naturalOrder());
        Long bestId = rowsByChip.keySet().stream().max(hardestFirst).orElseThrow();
        return new PersonalBestSummaryResponse(axis.get(bestId), rowsByChip.get(bestId).size());
    }

    /**
     * 암장 난이도 칩이 모두 통합 난이도에 매핑돼 있으면 {@code score_value}, 하나라도 미매핑이면 {@code sort_order} 로
     * 비교한다 — 두 척도를 섞어 비교할 수 없다(RANK-006 ⑤). 통합 난이도 칩은 {@code sortOrder} 가 곧 점수다.
     */
    private Function<Long, Integer> gymDifficultyScale(Map<Long, PersonalBestDifficultyResponse> axis,
            Set<Long> chipIds) {
        Map<Long, Optional<StandardDifficultyInfo>> standards = standardDifficultyApi.getStandardDifficulties(chipIds);
        boolean allMapped = chipIds.stream()
                .allMatch(id -> standards.getOrDefault(id, Optional.empty()).isPresent());
        return allMapped
                ? id -> standards.get(id).orElseThrow().scoreValue()
                : id -> axis.get(id).sortOrder();
    }

    private static LocalDate latestClimbDate(List<PersonalBestRecordRow> rows) {
        return rows.stream().map(PersonalBestRecordRow::climbDate).max(Comparator.naturalOrder()).orElseThrow();
    }

    private static List<PersonalBestRecordRow> pageOf(List<PersonalBestRecordRow> rows, RecordDateCursor cursor) {
        return rows.stream()
                .sorted(NEWEST_FIRST)
                .filter(row -> cursor.precedes(row.climbDate(), row.recordId()))
                .limit(PAGE_SIZE + 1L)
                .toList();
    }

    /** 표기는 페이지 행에 대해서만 묻는다. 칩 축 밖(검수 대기·비활성) 난이도도 행에는 이름을 붙인다. */
    private List<PersonalBestRecordResponse> toRecords(List<PersonalBestRecordRow> page, Map<Long, GymInfo> gyms) {
        if (page.isEmpty()) {
            return List.of();
        }
        Set<Long> difficultyIds = page.stream()
                .map(PersonalBestRecordRow::gymDifficultyId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> holdColorIds = page.stream()
                .map(PersonalBestRecordRow::gymHoldColorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, GymDifficultySummary> difficulties = difficultyIds.isEmpty()
                ? Map.of()
                : classificationApi.getGymDifficultySummaries(difficultyIds);
        Map<Long, Optional<StandardDifficultyInfo>> standards = difficultyIds.isEmpty()
                ? Map.of()
                : standardDifficultyApi.getStandardDifficulties(difficultyIds);
        Map<Long, HoldColorNaming> holdColors = holdColorIds.isEmpty()
                ? Map.of()
                : classificationApi.getGymHoldColorNamings(holdColorIds);
        return page.stream()
                .map(row -> toRecord(row, gyms.get(row.gymId()), difficulties, standards, holdColors))
                .toList();
    }

    private static PersonalBestRecordResponse toRecord(PersonalBestRecordRow row, GymInfo gym,
            Map<Long, GymDifficultySummary> difficulties, Map<Long, Optional<StandardDifficultyInfo>> standards,
            Map<Long, HoldColorNaming> holdColors) {
        GymDifficultySummary difficulty = row.gymDifficultyId() == null ? null : difficulties.get(row.gymDifficultyId());
        StandardDifficultyInfo standard = row.gymDifficultyId() == null
                ? null
                : standards.getOrDefault(row.gymDifficultyId(), Optional.empty()).orElse(null);
        HoldColorNaming holdColor = row.gymHoldColorId() == null ? null : holdColors.get(row.gymHoldColorId());
        return new PersonalBestRecordResponse(
                row.recordId(),
                PersonalBestGymResponse.from(gym),
                row.videoUrl(),
                row.thumbnailUrl(),
                standard == null
                        ? null
                        : new PersonalBestRecordResponse.StandardDifficulty(standard.standardDifficultyId(),
                                standard.name()),
                holdColor == null ? null : new PersonalBestRecordResponse.HoldColor(holdColor.name(),
                        holdColor.hexCode()),
                difficulty == null
                        ? null
                        : PersonalBestDifficultyResponse.of(difficulty.gymDifficultyId(), difficulty.naming(),
                                difficulty.sortOrder()),
                row.climbDate(),
                row.content());
    }

    /**
     * 칩 축과 그 모집단. 칩 키는 암장을 고르면 암장 난이도 ID, 전체 암장이면 통합 난이도 ID 이고 기록의 암장 난이도를
     * {@code chipByGymDifficulty} 로 칩 키에 잇는다. 이어지지 않는 기록은 전체에만 나온다.
     */
    private record Population(
            Map<Long, GymInfo> gyms,
            List<PersonalBestRecordRow> rows,
            Map<Long, PersonalBestDifficultyResponse> difficulties,
            Map<Long, Long> chipByGymDifficulty,
            Long selectedChip,
            boolean standardAxis
    ) {

        Long chipOf(PersonalBestRecordRow row) {
            return row.gymDifficultyId() == null ? null : chipByGymDifficulty.get(row.gymDifficultyId());
        }
    }
}
