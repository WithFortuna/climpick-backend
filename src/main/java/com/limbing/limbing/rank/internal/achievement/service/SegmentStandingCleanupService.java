package com.limbing.limbing.rank.internal.achievement.service;

import java.time.LocalDate;
import java.time.YearMonth;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.achievement.repository.SegmentScopeLockJpaRepository;
import com.limbing.limbing.rank.internal.achievement.repository.SegmentStandingJpaRepository;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 화면에서 내려간 기간의 세그먼트 TOP3 플래그·스코프 잠금 행을 지운다 (RANK-008 C).
 *
 * <p>직전 기간 하나(지난달·작년)는 남긴다. 기준일보다 시간대가 늦은 사용자는 아직 그 기간 안에 있어 평가가 그 행을
 * 다시 쓰는데, 먼저 지워 버리면 이미 TOP3 였던 사용자가 첫 진입으로 판정되어 같은 진입을 또 알린다.
 */
@Service
@RequiredArgsConstructor
public class SegmentStandingCleanupService {

    private final SegmentStandingJpaRepository segmentStandingJpaRepository;
    private final SegmentScopeLockJpaRepository segmentScopeLockJpaRepository;

    /** @return 지운 standings 행 수 */
    @Transactional
    public int deleteExpired(LocalDate today) {
        String monthKeyExclusive = YearMonth.from(today).minusMonths(1).toString();
        String yearKeyExclusive = String.valueOf(today.getYear() - 1);

        int deleted = segmentStandingJpaRepository.deleteExpired(SegmentPeriod.MONTH.name(), monthKeyExclusive)
                + segmentStandingJpaRepository.deleteExpired(SegmentPeriod.YEAR.name(), yearKeyExclusive);
        segmentScopeLockJpaRepository.deleteExpired(SegmentPeriod.MONTH.name(), monthKeyExclusive);
        segmentScopeLockJpaRepository.deleteExpired(SegmentPeriod.YEAR.name(), yearKeyExclusive);
        return deleted;
    }
}
