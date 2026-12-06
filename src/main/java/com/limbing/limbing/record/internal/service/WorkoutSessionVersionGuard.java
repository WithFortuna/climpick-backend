package com.limbing.limbing.record.internal.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.WorkoutSession;
import com.limbing.limbing.record.internal.repository.WorkoutSessionRepository;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 세션에 속한 기록을 고치는 트랜잭션을 세션 version 검사에 참여시킨다.
 *
 * <p>세션 수정(PUT)은 세션의 기록을 락 없이 옛 스냅샷으로 읽고 전 컬럼 UPDATE 한다. 다른 경로가 같은 기록을 겹쳐 고치면
 * 둘 다 옛 스냅샷으로 판단해 시도 횟수가 두 번 움직이거나 한쪽 변경이 옛 값으로 덮인다. 기록을 고치는 쪽도 세션 version 을
 * 올려 뒤에 커밋하는 쪽을 통째로 롤백시킨다.
 *
 * <p>상태가 실제로 바뀔 때만 부른다. 아무것도 바꾸지 않는 신호(재전송된 확정, 지연 도착한 실패)가 사용자의 세션 수정을
 * 충돌로 만들면 안 된다.
 */
@Component
@RequiredArgsConstructor
public class WorkoutSessionVersionGuard {

    private final WorkoutSessionRepository workoutSessionRepository;

    /** 참여한 세션을 돌려준다. 세션 없는 기록이거나 세션이 이미 삭제됐으면 비어 있다. */
    public Optional<WorkoutSession> joinVersionCheck(Record record) {
        if (record.getWorkoutSessionId() == null) {
            return Optional.empty();
        }
        return workoutSessionRepository.findByIdForEdit(record.getWorkoutSessionId());
    }
}
