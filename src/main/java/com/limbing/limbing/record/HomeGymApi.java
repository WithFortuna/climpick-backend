package com.limbing.limbing.record;

import java.util.Collection;
import java.util.Map;

/**
 * 홈짐 해석 PUBLIC API (USER-008 ②). 프로필 홈짐 카드와 같은 규칙으로 고른다 — 지정 홈짐이 활성이면 그것,
 * 아니면 평생 완등 기록이 가장 많은 활성 암장(동률이면 최근 완등 등록 순), 둘 다 없으면 없음.
 *
 * <p>랭크 보드(리더보드·톺아보기)의 행·내 카드가 쓴다. 화면마다 홈짐이 다르게 보이면 결함이라 규칙을 복제하지 않고
 * 여기로 묻는다.
 */
public interface HomeGymApi {

    /**
     * @return 홈짐이 정해진 사용자만 담은 맵(userId → gymId). ACTIVE 가 아닌 사용자와 홈짐이 없는 사용자는 빠진다
     */
    Map<Long, Long> resolveHomeGymIds(Collection<Long> userIds);
}
