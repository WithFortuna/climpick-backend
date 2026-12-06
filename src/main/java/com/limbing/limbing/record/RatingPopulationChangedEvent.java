package com.limbing.limbing.record;

/**
 * 어떤 사용자의 레이팅 모집단이 바뀌었다. 발행은 record, 수신은 rank 다.
 *
 * <p>[동기 수신이 계약이다] rank 는 이 이벤트를 발행 트랜잭션 안에서 동기로 받아 {@code rating_version} 을
 * 올린다. 그래야 기록 저장이 롤백되면 version 증가도 함께 되돌아간다. 그래서 <b>쓰기 트랜잭션 안에서
 * 발행해야 한다.</b> 재계산 자체는 커밋 후 비동기로 돈다.
 *
 * <p>version 을 싣지 않는다 — 재계산이 커밋 후에 직접 읽는다({@code RatingRefreshService} 참고).
 *
 * <p>모집단은 통계와 다르다. 표본이 기록 1 건이라(#203) 어느 문제에 귀속됐는지는 표본에 들어가지
 * 않는다 — {@code problemId}·{@code outdated} 만 바꾸는 전이(탈거 제보·전파, 홀드 교체 재귀속)는
 * 레이팅에 영향이 없으므로 발행하지 않는다.
 */
public record RatingPopulationChangedEvent(Long userId) {
}
