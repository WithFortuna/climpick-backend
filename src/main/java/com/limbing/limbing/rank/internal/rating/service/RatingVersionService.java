package com.limbing.limbing.rank.internal.rating.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.rating.repository.UserRatingJpaRepository;

import lombok.RequiredArgsConstructor;

/** [INTERNAL] 레이팅 재계산의 낙관적 동시성 토큰({@code rating_version}). */
@Service
@RequiredArgsConstructor
public class RatingVersionService {

    private final UserRatingJpaRepository userRatingJpaRepository;

    /**
     * 모집단을 바꾼 쓰기 트랜잭션에 <b>반드시 참여한다.</b> 기록 저장이 롤백되면 version 증가도 함께 되돌아가야
     * 하므로 트랜잭션 밖 호출은 {@code MANDATORY} 로 거부한다 — {@code REQUIRES_NEW} 로 떼어내면 기록이
     * 롤백돼도 version 만 올라가 재계산이 헛돈다.
     *
     * <p>한 트랜잭션에서 여러 사용자에게 부른다면 {@code userId} 오름차순이어야 한다 — 락 획득 순서가
     * 엇갈리면 동시에 도는 다른 트랜잭션과 데드락이 난다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void bump(Long userId) {
        userRatingJpaRepository.bumpRatingVersion(userId);
    }

    /** 재계산 경로가 계산 직전에 읽는다. 행이 없으면 0. */
    @Transactional(readOnly = true)
    public long currentVersion(Long userId) {
        return userRatingJpaRepository.findRatingVersion(userId).orElse(0L);
    }

    /**
     * 행이 없을 때만 version 0 으로 만든다. 모집단 변경 없이 재계산만 하는 경로(전체 재계산)가 행이 없어 반영이
     * 0 건으로 사라지지 않게 먼저 부른다. version 을 올리지 않으므로 진행 중인 재계산을 무효로 만들지 않는다.
     */
    @Transactional
    public void createIfAbsent(Long userId) {
        userRatingJpaRepository.createIfAbsent(userId);
    }
}
