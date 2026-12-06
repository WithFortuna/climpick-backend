package com.limbing.limbing.record.internal.service;

import java.time.Instant;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;
import com.limbing.limbing.user.UserApi;

import lombok.RequiredArgsConstructor;

/**
 * [INTERNAL] 등반일이 미래인지 판정한다.
 *
 * <p>[Bean Validation 을 쓰지 않는 이유] {@code @PastOrPresent} 는 "지금" 을 서버 JVM 타임존으로 구하는데
 * 배포 환경은 UTC 라, 한국 사용자가 자정~오전 9 시에 보낸 그 지역의 오늘 날짜가 미래로 판정돼 등록이
 * 막혔다. {@code climbDate} 는 클라이언트가 보낸 로컬 날짜이므로 비교 기준도 그 사용자 지역이어야 한다.
 * 요청 컨텍스트를 모르는 어노테이션으로는 표현할 수 없어 비즈니스 규칙으로 내렸다(convention §1).
 */
@Component
@RequiredArgsConstructor
public class ClimbDateValidator {

    private final UserApi userApi;

    /**
     * {@code now} 를 밖에서 받는다. 안에서 {@code LocalDate.now(zone)} 을 부르면 "어느 지역의 오늘과
     * 비교했는가" 가 실행 시각에 묶여, 테스트가 하루 중 일부 시간대에서만 회귀를 잡는다. 기준 지역은
     * 사용자 속성이므로 안에서 읽지만, "지금" 은 호출자가 정한다.
     */
    public void validateNotFuture(Long userId, LocalDate climbDate, Instant now) {
        LocalDate todayForUser = LocalDate.ofInstant(now, userApi.getTimeZone(userId));
        if (climbDate.isAfter(todayForUser)) {
            throw new RecordBusinessException(RecordErrorType.FUTURE_CLIMB_DATE_NOT_ALLOWED);
        }
    }
}
