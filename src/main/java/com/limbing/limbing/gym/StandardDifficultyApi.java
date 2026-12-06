package com.limbing.limbing.gym;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 짐 난이도 → 통합 난이도(standard difficulty) 매핑 배치 조회 PUBLIC API 인터페이스.
 *
 * <p>다른 모듈(예: Record)이 {@code gym_difficulty_id} 를 통합 난이도 점수로 환산할 때 사용한다.
 * 조회 경로는 gym 난이도 → 표준 난이도이며 problem 을 경유하지 않는다.
 */
public interface StandardDifficultyApi {

    /**
     * 짐 난이도 식별자들에 대한 통합 난이도 매핑을 배치 조회한다(읽기 전용).
     *
     * <p>결과 맵의 상태로 "미매핑"과 "존재하지 않음"을 구분한다.
     * <ul>
     *     <li>{@code gymDifficultyId} 자체가 존재하지 않으면 결과 맵에 포함되지 않는다.</li>
     *     <li>존재하지만 통합 난이도에 매핑되지 않았다면(표준 난이도 미지정) {@link Optional#empty()} 로 포함된다.</li>
     *     <li>매핑되어 있으면 {@link StandardDifficultyInfo} 를 담은 {@link Optional} 로 포함된다.</li>
     * </ul>
     */
    Map<Long, Optional<StandardDifficultyInfo>> getStandardDifficulties(Collection<Long> gymDifficultyIds);

    /**
     * 통합 난이도 식별자들을 배치 조회한다(읽기 전용). 존재하지 않는 id 는 결과 맵에서 빠진다.
     *
     * <p>다른 모듈(예: Crew)이 {@code standard_difficulty_id} 참조의 존재를 검증하고
     * 이름·점수를 조회할 때 사용한다.
     */
    Map<Long, StandardDifficultyInfo> getStandardDifficultiesByIds(Collection<Long> standardDifficultyIds);

    /**
     * 모든 통합 난이도를 scoreValue 오름차순으로 반환한다(읽기 전용).
     *
     * <p>id 순서는 난이도 순서가 아니므로('VB' 후행 시드) 범위 필터를 만들 때는 이 목록의 scoreValue 를 기준으로 한다.
     */
    List<StandardDifficultyInfo> getAllOrderedByScore();
}
