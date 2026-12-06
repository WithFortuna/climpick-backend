package com.limbing.limbing.rank.internal.achievement.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.limbing.limbing.gym.GymApi;
import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.achievement.domain.PersonalBestScore;
import com.limbing.limbing.rank.internal.personalbest.repository.PersonalBestQueryRepository;
import com.limbing.limbing.rank.internal.personalbest.repository.PersonalBestRecordRow;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 전체 기간·활성 암장 영상 완등의 통합 난이도 최고값 (RANK-008 D).
 *
 * <p>배포 백필(V110)과 같은 조건이어야 한다 — 비활성 암장 기록과 통합 난이도 미매핑 기록은 빠진다(AC4).
 * 어긋나면 배포 직후 첫 평가에서 거짓 PB 알림이 난다.
 */
@Component
@RequiredArgsConstructor
public class PersonalBestScoreReader {

    /** 같은 최고값이 여럿이면 그 값에 처음 닿은 기록을 딥링크로 쓴다. */
    private static final Comparator<Candidate> BEST_FIRST = Comparator
            .comparingInt((Candidate candidate) -> candidate.difficulty().scoreValue()).reversed()
            .thenComparing(candidate -> candidate.row().climbDate(), Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(candidate -> candidate.row().recordId());

    private final PersonalBestQueryRepository personalBestQueryRepository;
    private final GymApi gymApi;
    private final StandardDifficultyApi standardDifficultyApi;

    public Optional<PersonalBestScore> read(Long userId) {
        List<PersonalBestRecordRow> completions = personalBestQueryRepository.findAllVideoCompletions(userId);
        if (completions.isEmpty()) {
            return Optional.empty();
        }
        Set<Long> activeGymIds = gymApi.filterActiveGymIds(completions.stream()
                .map(PersonalBestRecordRow::gymId).filter(Objects::nonNull).distinct().toList());
        List<PersonalBestRecordRow> inActiveGyms = completions.stream()
                .filter(row -> activeGymIds.contains(row.gymId()) && row.gymDifficultyId() != null)
                .toList();
        if (inActiveGyms.isEmpty()) {
            return Optional.empty();
        }
        Map<Long, Optional<StandardDifficultyInfo>> difficulties = standardDifficultyApi.getStandardDifficulties(
                inActiveGyms.stream().map(PersonalBestRecordRow::gymDifficultyId).distinct().toList());
        return inActiveGyms.stream()
                .flatMap(row -> difficulties.getOrDefault(row.gymDifficultyId(), Optional.empty()).stream()
                        .map(difficulty -> new Candidate(row, difficulty)))
                .min(BEST_FIRST)
                .map(best -> new PersonalBestScore(best.difficulty().scoreValue(),
                        best.difficulty().standardDifficultyId(), best.difficulty().name(), best.row().recordId(),
                        best.row().climbDate()));
    }

    private record Candidate(PersonalBestRecordRow row, StandardDifficultyInfo difficulty) {
    }
}
