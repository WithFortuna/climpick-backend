package com.limbing.limbing.rank.internal.rating.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.rating.repository.LongListConverter;
import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [INTERNAL] 재계산 결과를 version 이 그대로일 때만 반영한다.
 *
 * <p>{@code RatingRefreshService} 와 빈을 나눈 이유: 같은 클래스 안에서 부르면 프록시를 거치지 않아
 * 트랜잭션 없이 {@code @Modifying} 이 실행된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RatingApplier {

    private final UserRatingJpaRepository userRatingJpaRepository;

    /**
     * 짧은 독립 쓰기 트랜잭션으로 끝낸다. <b>version 을 올린 트랜잭션 안에서 부르면 안 된다</b> — 바깥 트랜잭션이
     * 쥔 같은 행의 X 락을 이 UPDATE 가 기다리다 락 대기 시간 초과로 실패한다. 그래서 재계산은 커밋 후에만 돈다.
     *
     * @return 반영했으면 true. 더 새로운 version 에 밀려 버려졌으면 false 다 — 그 version 의 재계산이 대신 반영한다
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean apply(Long userId, UserRating rating, long version) {
        int applied = userRatingJpaRepository.applyRating(userId, rating.score(), rating.sampleCount(),
                LongListConverter.toJson(rating.unmappedGymIds()), version);
        if (applied == 0) {
            log.debug("[user-rating] superseded by a newer version: userId={}, version={}", userId, version);
        }
        return applied > 0;
    }
}
