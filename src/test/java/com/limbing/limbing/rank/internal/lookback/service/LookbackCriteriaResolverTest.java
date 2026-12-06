package com.limbing.limbing.rank.internal.lookback.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.limbing.limbing.crew.CrewApi;
import com.limbing.limbing.rank.internal.config.LookbackBandProperties;
import com.limbing.limbing.rank.internal.lookback.dto.LookbackRequest;
import com.limbing.limbing.user.UserApi;

@ExtendWith(MockitoExtension.class)
@DisplayName("LookbackCriteriaResolver 단위 테스트")
class LookbackCriteriaResolverTest {

    private static final Long VIEWER_ID = 1L;
    private static final ZoneId EARLIEST_ZONE = ZoneId.of("Pacific/Kiritimati");
    private static final ZoneId LATEST_ZONE = ZoneId.of("Etc/GMT+12");

    @Mock
    private LookbackBandProperties bandProperties;

    @Mock
    private UserApi userApi;

    @Mock
    private CrewApi crewApi;

    @InjectMocks
    private LookbackCriteriaResolver lookbackCriteriaResolver;

    @Test
    @DisplayName("UTC 로는 아직 지난달이어도 보는 사람에게 이미 시작된 이번 달은 미래 달이 아니다")
    void shouldAcceptViewerCurrentMonth_whenUtcIsStillPreviousMonth() {
        // given
        LocalDate viewerToday = LocalDate.of(2026, 11, 1);

        // when
        LookbackCriteria criteria = lookbackCriteriaResolver.resolve(VIEWER_ID, monthOf(YearMonth.of(2026, 11)),
                viewerToday);

        // then
        assertThat(criteria.period().startInclusive()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(criteria.period().endExclusive()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    @DisplayName("이번 달은 보는 사람 timezone 의 오늘로 정한다")
    void shouldResolveCurrentMonthInViewerZone_whenMonthRequested() {
        // given
        given(userApi.getTimeZone(VIEWER_ID)).willReturn(EARLIEST_ZONE);
        YearMonth viewerMonth = YearMonth.now(EARLIEST_ZONE);

        // when
        LookbackCriteria criteria = lookbackCriteriaResolver.resolve(VIEWER_ID, monthOf(viewerMonth));

        // then
        assertThat(criteria.period().startInclusive()).isEqualTo(viewerMonth.atDay(1));
        then(userApi).should().getTimeZone(VIEWER_ID);
    }

    @Test
    @DisplayName("올해는 보는 사람 timezone 의 오늘로 정한다")
    void shouldResolveCurrentYearInViewerZone_whenYearRequested() {
        // given
        given(userApi.getTimeZone(VIEWER_ID)).willReturn(LATEST_ZONE);

        // when
        LookbackCriteria criteria = lookbackCriteriaResolver.resolve(VIEWER_ID, period("YEAR", null, null));

        // then
        assertThat(criteria.period().startInclusive()).isEqualTo(Year.now(LATEST_ZONE).atDay(1));
    }

    private static LookbackRequest monthOf(YearMonth month) {
        return period("MONTH", month.getYear(), month.getMonthValue());
    }

    private static LookbackRequest period(String period, Integer year, Integer month) {
        return new LookbackRequest(period, year, month, null, null, null, null, null, null, null, null, null);
    }
}
