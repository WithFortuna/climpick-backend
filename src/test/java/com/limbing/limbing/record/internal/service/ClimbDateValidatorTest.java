package com.limbing.limbing.record.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.record.internal.exception.RecordBusinessException;
import com.limbing.limbing.record.internal.exception.RecordErrorType;
import com.limbing.limbing.user.UserApi;

/**
 * 미래 판정의 기준이 서버가 아니라 <b>사용자 지역</b>인지 확인한다.
 *
 * <p>[왜 now 를 넘기는가] 서버 시각을 그대로 쓰면 두 지역의 날짜가 갈리는 시간대에만 회귀가 드러난다.
 * 예컨대 UTC+14 를 서버(UTC)와 비교하는 단언은 UTC 10 시 이전에는 두 날짜가 같아져 잘못된 코드도
 * 통과시킨다. 시각을 고정하면 하루 중 언제 돌려도 같은 판정을 검증한다.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("등반일 미래 판정")
class ClimbDateValidatorTest {

    private static final Long USER_ID = 1L;

    /** UTC 로는 8/11 정오. UTC+14 지역에서는 이미 8/12 다. */
    private static final Instant UTC_AUG_11_NOON = Instant.parse("2026-08-11T12:00:00Z");
    /** UTC 로는 8/11 새벽. UTC-11 지역에서는 아직 8/10 이다. */
    private static final Instant UTC_AUG_11_DAWN = Instant.parse("2026-08-11T05:00:00Z");

    private static final ZoneId AHEAD_OF_UTC = ZoneId.of("Pacific/Kiritimati");  // UTC+14
    private static final ZoneId BEHIND_UTC = ZoneId.of("Pacific/Midway");        // UTC-11

    @Mock
    private UserApi userApi;

    @InjectMocks
    private ClimbDateValidator climbDateValidator;

    @Test
    @DisplayName("서버가 8/11 이어도 사용자 지역이 8/12 라면 8/12 는 미래가 아니다")
    void shouldAccept_whenDateIsTodayInUserZoneThoughFutureInUtc() {
        // given - 전제부터 고정한다: 같은 순간이 UTC 로는 8/11, 이 지역에서는 8/12 다
        assertThat(LocalDate.ofInstant(UTC_AUG_11_NOON, ZoneId.of("UTC"))).isEqualTo(LocalDate.of(2026, 8, 11));
        assertThat(LocalDate.ofInstant(UTC_AUG_11_NOON, AHEAD_OF_UTC)).isEqualTo(LocalDate.of(2026, 8, 12));
        given(userApi.getTimeZone(USER_ID)).willReturn(AHEAD_OF_UTC);

        // when & then - 서버 기준으로 판정했다면 내일로 보고 막는다
        assertThatCode(() -> climbDateValidator.validateNotFuture(
                USER_ID, LocalDate.of(2026, 8, 12), UTC_AUG_11_NOON))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("서버가 8/11 이어도 사용자 지역이 8/10 이라면 8/11 은 미래다")
    void shouldReject_whenDateIsTomorrowInUserZoneThoughTodayInUtc() {
        // given - 같은 순간이 UTC 로는 8/11, 이 지역에서는 아직 8/10 이다
        assertThat(LocalDate.ofInstant(UTC_AUG_11_DAWN, ZoneId.of("UTC"))).isEqualTo(LocalDate.of(2026, 8, 11));
        assertThat(LocalDate.ofInstant(UTC_AUG_11_DAWN, BEHIND_UTC)).isEqualTo(LocalDate.of(2026, 8, 10));
        given(userApi.getTimeZone(USER_ID)).willReturn(BEHIND_UTC);

        // when & then - 서버 기준으로 판정했다면 오늘로 보고 통과시킨다
        assertThatThrownBy(() -> climbDateValidator.validateNotFuture(
                USER_ID, LocalDate.of(2026, 8, 11), UTC_AUG_11_DAWN))
                .isInstanceOf(RecordBusinessException.class)
                .hasFieldOrPropertyWithValue("errorType", RecordErrorType.FUTURE_CLIMB_DATE_NOT_ALLOWED);
    }

    @Test
    @DisplayName("사용자 지역의 오늘은 경계값이라 통과한다")
    void shouldAccept_whenDateIsExactlyTodayInUserZone() {
        given(userApi.getTimeZone(USER_ID)).willReturn(AHEAD_OF_UTC);

        assertThatCode(() -> climbDateValidator.validateNotFuture(
                USER_ID, LocalDate.of(2026, 8, 12), UTC_AUG_11_NOON))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("사용자 지역 기준으로 하루라도 앞서면 거부한다")
    void shouldReject_whenDateIsOneDayAheadOfUserToday() {
        given(userApi.getTimeZone(USER_ID)).willReturn(AHEAD_OF_UTC);

        assertThatThrownBy(() -> climbDateValidator.validateNotFuture(
                USER_ID, LocalDate.of(2026, 8, 13), UTC_AUG_11_NOON))
                .isInstanceOf(RecordBusinessException.class)
                .hasFieldOrPropertyWithValue("errorType", RecordErrorType.FUTURE_CLIMB_DATE_NOT_ALLOWED);
    }

    @Test
    @DisplayName("과거 날짜는 지역과 무관하게 통과한다")
    void shouldAccept_whenDateIsInThePast() {
        given(userApi.getTimeZone(USER_ID)).willReturn(BEHIND_UTC);

        assertThatCode(() -> climbDateValidator.validateNotFuture(
                USER_ID, LocalDate.of(2026, 7, 1), UTC_AUG_11_DAWN))
                .doesNotThrowAnyException();
    }
}
