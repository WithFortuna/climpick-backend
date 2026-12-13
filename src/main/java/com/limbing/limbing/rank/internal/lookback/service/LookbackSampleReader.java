package com.limbing.limbing.rank.internal.lookback.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.gym.ClassificationApi;
import com.limbing.limbing.gym.DifficultyNaming;
import com.limbing.limbing.gym.StandardDifficultyApi;
import com.limbing.limbing.gym.StandardDifficultyInfo;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackRecordResponse;
import com.limbing.limbing.rank.internal.lookback.repository.LookbackQueryRepository;
import com.limbing.limbing.rank.internal.lookback.repository.LookbackSampleRow;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 톺아보기 상세(RANK-004 ⑦)의 내 표본·기록 읽기. 메서드마다 읽기 전용 트랜잭션을 연다. */
@Component
@RequiredArgsConstructor
class LookbackSampleReader {

    private final LookbackQueryRepository lookbackQueryRepository;
    private final StandardDifficultyApi standardDifficultyApi;
    private final ClassificationApi classificationApi;

    /** 통합 난이도에 매핑된 표본 하나와 그 배점. */
    record MySample(LookbackSampleRow row, StandardDifficultyInfo standard) {
    }

    /** 통합 난이도에 매핑된 표본만. 미매핑 난이도는 배점이 없어 레이팅·추이·목록 어디에도 싣지 않는다. */
    @Transactional(readOnly = true)
    List<MySample> mySamples(Long userId, ClimbDateWindow period) {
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

    /** 페이지 행에 암장·난이도 이름을 입힌다. */
    @Transactional(readOnly = true)
    List<LookbackRecordResponse> records(List<MySample> page) {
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
}
