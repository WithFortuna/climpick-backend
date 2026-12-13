package com.limbing.limbing.record.internal.statistics;

/**
 * [INTERNAL] 사용자의 통계 모집단(COMPLETED 기록·운동 세션)이 바뀌었다는 사실. 모듈 밖으로 나가지 않는다.
 *
 * <p>Modulith 가 publication 을 JSON 으로 저장하므로 직렬화 가능한 값만 싣는다.
 */
public record StatisticsChangedEvent(Long userId) {
}
