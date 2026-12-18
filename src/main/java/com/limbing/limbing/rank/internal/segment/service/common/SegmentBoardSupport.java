package com.limbing.limbing.rank.internal.segment.service.common;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.common.exception.BusinessException;
import com.limbing.limbing.gym.GymApi;
import com.limbing.limbing.gym.GymInfo;
import com.limbing.limbing.rank.internal.exception.RankErrorType;
import com.limbing.limbing.rank.internal.segment.dto.SegmentGymResponse;
import com.limbing.limbing.rank.internal.segment.dto.SegmentIdentity;
import com.limbing.limbing.rank.internal.util.RankCursor;
import com.limbing.limbing.rank.internal.util.SegmentPeriod;
import com.limbing.limbing.user.UserApi;
import com.limbing.limbing.user.UserSummaryInfo;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 세 보드가 공유하는 요청 해석·페이지 자르기·신원 입히기.
 *
 * <p>DB 를 읽는 메서드({@link #resolve}, 신원 조회)만 읽기 전용 트랜잭션을 연다. 페이지 자르기 같은 순수 계산은
 * 커넥션을 잡지 않도록 트랜잭션을 걸지 않는다.
 */
@Component
@RequiredArgsConstructor
public class SegmentBoardSupport {

    static final int PREVIEW_SIZE = 3;

    private static final int MIN_PAGE_SIZE = 1;
    private static final int MAX_PAGE_SIZE = 50;

    private final GymApi gymApi;
    private final UserApi userApi;

    /** 암장 검증을 기간 해석보다 먼저 한다 — 없는 암장이면 기간 파라미터와 무관하게 404 다. */
    @Transactional(readOnly = true)
    public SegmentScope resolve(Long viewerId, Long gymId, String period) {
        SegmentGymResponse gym = requireActiveGym(gymId);
        SegmentPeriod segmentPeriod = parsePeriod(period);
        LocalDate viewerToday = LocalDate.now(userApi.getTimeZone(viewerId));
        return new SegmentScope(gym, segmentPeriod, segmentPeriod.toClimbDateWindow(viewerToday));
    }

    /**
     * 비활성 암장은 없는 암장과 같이 404 다 — {@code getGymInfos} 가 활성 암장만 내린다. 단말에 남은 옛 선택은 404 를
     * 받고 암장 검색에서 다시 고른다.
     */
    private SegmentGymResponse requireActiveGym(Long gymId) {
        GymInfo gym = gymApi.getGymInfos(List.of(gymId)).get(gymId);
        if (gym == null) {
            throw new BusinessException(RankErrorType.RANK_GYM_NOT_FOUND);
        }
        return new SegmentGymResponse(gymId, gym.name());
    }

    /**
     * enum 바인딩에 맡기지 않는다 — 형 변환 실패는 전역 핸들러가 일반 {@code BAD_REQUEST} 로 내리는데, 보드 필터
     * 오류는 다른 필터와 같은 {@code RANK_INVALID_FILTER} 로 맞춘다.
     */
    private SegmentPeriod parsePeriod(String period) {
        try {
            return SegmentPeriod.valueOf(
                    period.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BusinessException(RankErrorType.RANK_INVALID_FILTER);
        }
    }

    /** 해석할 수 없는 커서는 첫 페이지로 본다({@link RankCursor} 규칙). */
    public <S extends SegmentStanding> SegmentPage<S> page(List<S> standings, String cursor, int size) {
        int pageSize = Math.min(MAX_PAGE_SIZE, Math.max(MIN_PAGE_SIZE, size));
        RankCursor position = RankCursor.decode(cursor).orElseGet(RankCursor::first);
        List<S> window = standings.stream()
                .filter(standing -> position.precedes(standing.score(), standing.userId()))
                .limit(pageSize + 1L)
                .toList();
        boolean hasNext = window.size() > pageSize;
        List<S> rows = hasNext ? window.subList(0, pageSize) : window;
        String nextCursor = hasNext
                ? RankCursor.encode(rows.getLast().score(), rows.getLast().userId())
                : null;
        return new SegmentPage<>(rows, nextCursor, hasNext, standings.size());
    }

    public <S extends SegmentStanding> List<S> top(List<S> standings) {
        return standings.stream().limit(PREVIEW_SIZE).toList();
    }

    public <S extends SegmentStanding> Optional<S> mine(List<S> standings, Long viewerId) {
        return standings.stream().filter(standing -> standing.userId().equals(viewerId)).findFirst();
    }

    /** 상세 목록용. 페이지 행과 내 행의 신원만 불러 입힌다. */
    @Transactional(readOnly = true)
    public <S extends SegmentStanding, R> Rows<R> dress(Long viewerId, List<S> rows, Optional<S> mine,
            BiFunction<S, SegmentIdentity, R> toRow) {
        Set<Long> userIds = Stream.concat(rows.stream(), mine.stream())
                .map(SegmentStanding::userId)
                .collect(Collectors.toCollection(HashSet::new));
        return dress(rows, mine, identities(viewerId, userIds), toRow);
    }

    /**
     * 불러 둔 신원을 입힌다. 캐시가 만들어진 뒤 탈퇴한 사용자는 신원이 없어 행에서 빠진다 — 순위 번호는
     * 캐시가 만료될 때 다시 매겨진다.
     */
    public <S extends SegmentStanding, R> Rows<R> dress(List<S> rows, Optional<S> mine,
            Map<Long, SegmentIdentity> identities, BiFunction<S, SegmentIdentity, R> toRow) {
        List<R> dressedRows = rows.stream()
                .filter(standing -> identities.containsKey(standing.userId()))
                .map(standing -> toRow.apply(standing, identities.get(standing.userId())))
                .toList();
        R dressedMine = mine
                .filter(standing -> identities.containsKey(standing.userId()))
                .map(standing -> toRow.apply(standing, identities.get(standing.userId())))
                .orElse(null);
        return new Rows<>(dressedRows, dressedMine);
    }

    /** 보여 줄 행의 신원. 차단 목록과 사용자 요약을 한 번씩만 부른다. */
    @Transactional(readOnly = true)
    public Map<Long, SegmentIdentity> identities(Long viewerId, Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> blockedUserIds = userApi.getBlockedUserIdsEitherDirection(viewerId);
        return userApi.getActiveUserSummaries(userIds).stream()
                .collect(Collectors.toMap(UserSummaryInfo::userId,
                        summary -> SegmentIdentity.of(summary,
                                !Objects.equals(summary.userId(), viewerId)
                                        && blockedUserIds.contains(summary.userId()))));
    }

    /** 신원을 입힌 페이지 행과 내 행. 내가 모집단 밖이면 {@code mine} 은 null 이다. */
    public record Rows<R>(List<R> rows, R mine) {
    }
}
