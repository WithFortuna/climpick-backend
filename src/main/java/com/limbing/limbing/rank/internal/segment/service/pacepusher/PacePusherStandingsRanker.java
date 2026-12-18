package com.limbing.limbing.rank.internal.segment.service.pacepusher;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.rank.internal.segment.repository.SegmentBoardQueryRepository;
import com.limbing.limbing.rank.internal.segment.repository.UserVisitRow;
import com.limbing.limbing.rank.internal.segment.service.common.BoardEntry;
import com.limbing.limbing.rank.internal.segment.service.common.WithdrawnUserExcluder;
import com.limbing.limbing.rank.internal.util.ClimbDateWindow;
import com.limbing.limbing.rank.internal.util.PacePusherScoreTable;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] Pace Pusher 순위를 DB 에서 계산한다 (RANK-005 ⑧). 캐시는 모른다.
 *
 * <p>행 조회 → 탈퇴자 제외 → 점수 계산 → 순위. 쿼리가 이미 사용자별로 모아 오므로 행 하나가 곧 한 사용자다.
 *
 * <p>읽기 전용 트랜잭션을 연다. 캐시는 {@link PacePusherStandingsLoader} 가 트랜잭션 밖에서 다룬다. 성취 평가처럼
 * 이미 트랜잭션 안에서 불리면 그 트랜잭션에 참여한다.
 */
@Component
@RequiredArgsConstructor
class PacePusherStandingsRanker {

    private final SegmentBoardQueryRepository segmentBoardQueryRepository;
    private final PacePusherScoreTable pacePusherScoreTable;
    private final WithdrawnUserExcluder withdrawnUserExcluder;

    @Transactional(readOnly = true)
    public PacePusherStandings rankPacePusher(Long gymId, SegmentPeriod period, ClimbDateWindow window) {
        List<UserVisitRow> rows = segmentBoardQueryRepository.summarizeVisitsByUser(gymId, window);
        List<PacePusherEntry> entries =
                scorePacePusher(withdrawnUserExcluder.exclude(rows, UserVisitRow::userId), period);
        return new PacePusherStandings(BoardEntry.rankByScore(entries));
    }

    private List<PacePusherEntry> scorePacePusher(List<UserVisitRow> rows, SegmentPeriod period) {
        return rows.stream()
                .map(row -> {
                    int visitDays = Math.toIntExact(row.visitDays());
                    return new PacePusherEntry(row.userId(),
                            pacePusherScoreTable.score(period, visitDays, row.completedCount()),
                            visitDays, row.completedCount());
                })
                .toList();
    }
}
