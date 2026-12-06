package com.limbing.limbing.gym;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 분류(암장·섹터·난이도·홀드 색) 표기 조회 PUBLIC API 인터페이스.
 *
 * <p>기록이 문제(problem)에 귀속되지 않아도 자체 보유한 분류 식별자로 이름을 조회할 수 있게 한다.
 */
public interface ClassificationApi {

    /**
     * 분류 식별자들에 대한 표기를 조회한다(읽기 전용).
     * 식별자가 null 이거나 존재하지 않으면 해당 표기는 null 로 반환된다.
     */
    ClassificationNames getClassificationNames(Long gymId, Long sectorId, Long gymDifficultyId, Long gymHoldColorId);

    /**
     * 이미 참조한 암장(기록·홈짐·관심 암장·크루 체크인 등)의 이름을 배치 조회한다. 비활성 암장도 포함하고,
     * 존재하지 않는 ID 는 결과 맵에 포함되지 않는다.
     *
     * <p>암장 상태 × 맥락 노출·허용표({@code docs/gym-scheme-exposure-policy.drawio})에서 비활성 암장은
     * 공용 조회와 쓰기에서만 빠지고, 이미 참조한 데이터의 조회에는 노출한다. 그래서 이 조회의 결과로
     * 활성 여부를 판정하면 안 된다 — 쓰기 검증은 {@code GymApi.isGymActive} 로 한다.
     */
    Map<Long, String> getGymNames(Collection<Long> gymIds);

    /** 섹터 이름을 배치 조회한다. 존재하지 않는 ID 는 결과 맵에 포함되지 않는다. */
    Map<Long, String> getSectorNames(Collection<Long> sectorIds);

    /** 난이도 표기를 배치 조회한다. 존재하지 않는 ID 는 결과 맵에 포함되지 않는다. */
    Map<Long, DifficultyNaming> getGymDifficultyNamings(Collection<Long> gymDifficultyIds);

    /** 홀드 색 표기를 배치 조회한다. 존재하지 않는 ID 는 결과 맵에 포함되지 않는다. */
    Map<Long, HoldColorNaming> getGymHoldColorNamings(Collection<Long> gymHoldColorIds);

    /** 난이도 요약(표기·정렬 순서·상태)을 배치 조회한다. 존재하지 않는 ID 는 결과 맵에 포함되지 않는다. */
    Map<Long, GymDifficultySummary> getGymDifficultySummaries(Collection<Long> gymDifficultyIds);

    /**
     * 암장의 확정(CONFIRMED) 홀드 색을 정렬 순서대로 조회하되, {@code gymHoldColorId} 가 그 암장의 검수 대기 색이면
     * 그 색도 정렬 순서 자리에 함께 담는다. 다른 검수 대기 색과 비활성 색은 제외한다.
     * {@code gymHoldColorId} 는 null 이어도 되며, 존재하지 않는 암장이면 빈 목록이다.
     */
    List<GymHoldColorInfo> getConfirmedHoldColorsIncluding(Long gymId, Long gymHoldColorId);

    /**
     * 암장의 확정(CONFIRMED) 난이도를 정렬 순서대로 조회한다. 검수 대기·비활성 난이도는 제외한다.
     * 존재하지 않는 암장이면 빈 목록이다.
     */
    List<GymDifficultyInfo> getConfirmedDifficulties(Long gymId);

    /**
     * {@code viewerId} 가 기록을 만들거나 고칠 때 새로 고를 수 있는 그 암장의 난이도·홀드 색. 노출·허용표의
     * "개인 리소스 쓰기" 칸이다 — 확정 항목과 본인이 제보한 검수 대기 항목. 비활성·없는 암장이면
     * {@link SchemeSelectionOptions#unavailable()}.
     */
    SchemeSelectionOptions getSelectionOptions(Long gymId, Long viewerId);
}
