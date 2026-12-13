package com.limbing.limbing.rank.internal.rating.service;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 레이팅을 다시 계산해 반영한다. 이벤트 경로·stale 갱신 배치·전체 재계산의 공통 진입점.
 *
 * <p>[version 을 여기서 읽는 이유] 쓰기 경로는 {@code bump} 만 하고 값을 돌려받지 않는다.
 * 이 메서드는 기록 저장이 <b>커밋된 뒤</b>에만 불리므로, 여기서 읽은 version 은 자기를 깨운 저장을
 * 이미 포함한다. 덕분에 쓰기 트랜잭션이 문장 하나로 끝나 행 락 보유 시간이 짧아지고, 배치도 같은
 * 경로를 그대로 쓴다.
 *
 * <p>계산 도중 기록이 저장되면 최종 반영이 0 건이 되고, 그 저장이 띄운 재계산이 대신 반영한다.
 *
 * <p>랭크 성취(RANK-008)는 모른다 — 반영 여부만 돌려주고, 성취를 평가할지 스냅샷만 맞출지는 재계산을 띄운 호출자가
 * 정한다. 사용자 행동 경로는 평가 이벤트를 내고, 배치·관리자 경로는 스냅샷을 알림 없이 맞춘다.
 */
@Service
@RequiredArgsConstructor
public class RatingRefreshService {

    private final RatingCalculator ratingCalculator;
    private final RatingVersionService ratingVersionService;
    private final RatingApplier ratingApplier;

    /**
     * <b>여기에 트랜잭션을 걸지 않는다.</b> 두 조회는 각자의 짧은 읽기 트랜잭션에서, 반영은
     * {@link RatingApplier} 의 독립 쓰기 트랜잭션에서 돈다. 읽기 전용 트랜잭션 안에서 쓰기를 중첩시키지 않기 위해서다.
     *
     * <p>스냅샷을 공유하지 않아도 불변식은 성립한다 — <b>version 을 기록 조회보다 먼저 읽기만 하면</b>
     * 기록 조회는 그 version 이 함의하는 것을 모두 포함한다(더 볼 수는 있어도 덜 볼 수는 없다).
     * 더 본 경우는 그 사이 version 이 또 올라갔다는 뜻이라 반영 단계의 비교에서 걸러진다.
     *
     * <p>호출 스레드에서 저장까지 끝나고 실패는 호출자에게 전파된다. 이벤트 경로는 재계산 풀의 스레드가,
     * 배치는 스케줄러 스레드가 사용자를 하나씩 처리한다.
     *
     * @return 반영했으면 true. 더 새로운 version 에 밀려 버려졌으면 false 다 — 그 version 의 재계산이 대신 반영한다
     */
    public boolean refresh(Long userId) {
        long version = ratingVersionService.currentVersion(userId);
        UserRating rating = ratingCalculator.calculate(userId);
        return ratingApplier.apply(userId, rating, version);
    }
}
