package com.limbing.limbing.crew;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Crew 모듈의 PUBLIC API 인터페이스.
 *
 * [핵심 개념] 다른 모듈이 Crew 정보가 필요할 때,
 * Crew 엔티티를 직접 참조하지 않고 이 인터페이스를 통해 "동기 호출"한다.
 * → 모듈 간 결합도를 인터페이스 수준으로 낮춤
 */
public interface CrewApi {

    CrewResponse findById(Long crewId);

    Optional<CrewResponse> findByIdOptional(Long crewId);

    /** 크루 ID → 이름. 한 번의 조회로 여러 크루의 이름만 얻는다. 없는(삭제된) 크루는 결과에서 빠진다. */
    Map<Long, String> getCrewNames(Collection<Long> crewIds);

    boolean existsById(Long crewId);

    List<CrewResponse> findAll();

    List<Long> getFellowCrewMemberUserIds(Long userId);

    /**
     * 크루의 ACTIVE 멤버 목록을 반환한다. 존재하지 않는 크루면 빈 목록.
     * 크루 존재/상태 검증은 호출자가 {@link #findByIdOptional(Long)} 로 수행한다.
     */
    List<CrewMemberInfo> getActiveCrewMembers(Long crewId);

    /**
     * 사용자가 ACTIVE 멤버십을 가진 크루 목록을 반환한다 (크루 id 내림차순).
     * 크루 상태는 필터링하지 않으므로 해체(DISBANDED)된 크루도 포함된다 —
     * 필요하면 호출자가 {@link CrewResponse#status()} 로 거른다.
     */
    List<CrewResponse> getActiveMembershipCrews(Long userId);

    /**
     * 사용자가 해당 크루의 ACTIVE 멤버인지 여부를 반환한다.
     */
    boolean isActiveMember(Long crewId, Long userId);

    /**
     * 해산(DISBANDED)된 크루의 ID 목록을 반환한다.
     * 다운스트림 모듈(예: chat)의 해산 후처리(리소스 비활성화/정리)용.
     */
    List<Long> getDisbandedCrewIds();
}
