package com.limbing.limbing.rank.internal.segment.service.common;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 탈퇴자의 행을 뺀다. 세 보드 모두 순위를 매기기 전에 부른다(10.1 ⑥) — 순위를 매긴 뒤 빼면 순위 번호에
 * 구멍이 난다.
 */
@Component
@RequiredArgsConstructor
public class WithdrawnUserExcluder {

    private final UserApi userApi;

    /** 보드 ranker 의 트랜잭션 안에서 불리면 거기에 참여한다. */
    @Transactional(readOnly = true)
    public <T> List<T> exclude(List<T> rows, Function<T, Long> userIdOf) {
        Set<Long> activeUserIds = activeUserIds(rows.stream().map(userIdOf).toList());
        return rows.stream()
                .filter(row -> activeUserIds.contains(userIdOf.apply(row)))
                .toList();
    }

    private Set<Long> activeUserIds(Collection<Long> userIds) {
        Set<Long> distinct = Set.copyOf(userIds);
        if (distinct.isEmpty()) {
            return Set.of();
        }
        return userApi.getActiveUserIds(distinct);
    }
}
