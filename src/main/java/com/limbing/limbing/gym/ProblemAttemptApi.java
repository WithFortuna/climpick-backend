package com.limbing.limbing.gym;

/**
 * Problem 모듈의 PUBLIC API 인터페이스.
 *
 * [핵심 개념] 다른 모듈(예: Record)이 Problem 을 다룰 때
 * Problem 엔티티를 직접 참조하지 않고 이 인터페이스를 통해 "동기 호출"한다.
 */
public interface ProblemAttemptApi {

    /**
     * 해당 문제의 누적 시도 횟수를 {@code amount} 만큼 조정한다.
     *
     * <p>기록 하나가 여러 번의 시도를 담으므로 1 이 아니라 기록의 시도 횟수만큼 움직인다.
     * 기록 수정으로 시도 횟수가 줄거나 다른 문제로 재귀속되면 음수 {@code amount} 로 되돌린다.
     */
    void adjustAttemptCount(Long problemId, int amount);
}
