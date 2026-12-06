package com.limbing.limbing.gym;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gym 모듈의 PUBLIC API 인터페이스.
 *
 * [핵심 개념] 다른 모듈(예: Record)이 암장을 다룰 때 Gym 엔티티를 직접 참조하지 않고
 * 이 인터페이스를 통해 "동기 호출"한다.
 */
public interface GymApi {

    /**
     * 키워드와 매칭되는 활성 암장의 식별자를 조회한다(읽기 전용).
     *
     * <p>초성만으로 이루어진 키워드는 암장명 초성으로, 그 외에는 암장명·지역·주소로 매칭한다.
     * 매칭되는 암장이 없으면 빈 목록을 반환한다.
     */
    List<Long> searchGymIdsByKeyword(String keyword);

    /**
     * 암장이 존재하지 않거나 Activer가 아니라면 False
     */
    boolean isGymActive(Long gymId);

    /**
     * 활성 암장 식별자들의 이름·지역을 배치 조회한다(읽기 전용). 존재하지 않거나 비활성인 id 는 결과 맵에서 빠진다.
     *
     * <p>비활성 암장은 "암장이 아닌 데이터"라 관리자 화면 밖으로는 노출하지 않는다.
     */
    Map<Long, GymInfo> getGymInfos(Collection<Long> gymIds);

    /** 활성 암장의 이름·지역·좌표를 배치 조회한다(읽기 전용). 존재하지 않거나 비활성인 id 는 결과 맵에서 빠진다. */
    Map<Long, GymLocationInfo> getGymLocations(Collection<Long> gymIds);

    /** 주어진 식별자 중 활성 암장인 것만 돌려준다(읽기 전용). 여러 암장을 한 번에 검증할 때 쓴다. */
    Set<Long> filterActiveGymIds(Collection<Long> gymIds);

    /**
     * 지역(region)이 정확히 일치하는 활성 암장의 식별자를 조회한다(읽기 전용). 없으면 빈 목록.
     *
     * <p>다른 모듈(예: Crew)이 지역 필터를 암장 id 집합으로 환산할 때 사용한다.
     */
    List<Long> findGymIdsByRegion(String region);
}
