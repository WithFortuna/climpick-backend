package com.limbing.limbing.common.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;

@ExtendWith(MockitoExtension.class)
@DisplayName("EventPublicationResubmitScheduler 단위 테스트")
class EventPublicationResubmitSchedulerTest {

	@Mock
	private FailedEventPublications failedEventPublications;

	@Captor
	private ArgumentCaptor<ResubmissionOptions> optionsCaptor;

	@InjectMocks
	private EventPublicationResubmitScheduler scheduler;

	@Test
	@DisplayName("FAILED publication 재발행을 minAge·batchSize·maxInFlight 와 함께 위임한다")
	void shouldResubmitFailedPublicationsWithOptions_whenSweeping() {
		// when
		scheduler.resubmitStalePublications();

		// then
		then(failedEventPublications).should().resubmit(optionsCaptor.capture());
		assertThat(optionsCaptor.getValue().getMinAge()).isEqualTo(Duration.ofMinutes(10));
		assertThat(optionsCaptor.getValue().getBatchSize()).isEqualTo(100);
		assertThat(optionsCaptor.getValue().getMaxInFlight()).isEqualTo(50);
	}

	@Test
	@DisplayName("한 번도 재발행된 적 없는 publication 은 재발행 대상에 포함한다")
	void shouldIncludePublication_whenNeverResubmitted(@Mock EventPublication publication) {
		// given
		given(publication.getLastResubmissionDate()).willReturn(null);

		// when
		boolean included = capturedFilterAccepts(publication);

		// then
		assertThat(included).isTrue();
	}

	@Test
	@DisplayName("쿨다운(10분) 안에 이미 재발행된 publication 은 아직 실행 중으로 보고 제외한다")
	void shouldExcludePublication_whenResubmittedWithinCoolDown(@Mock EventPublication publication) {
		// given
		given(publication.getLastResubmissionDate()).willReturn(Instant.now().minus(Duration.ofMinutes(1)));

		// when
		boolean included = capturedFilterAccepts(publication);

		// then
		assertThat(included).isFalse();
	}

	@Test
	@DisplayName("쿨다운(10분)이 지난 publication 은 다시 재발행 대상에 포함한다")
	void shouldIncludePublication_whenCoolDownElapsed(@Mock EventPublication publication) {
		// given
		given(publication.getLastResubmissionDate()).willReturn(Instant.now().minus(Duration.ofMinutes(11)));

		// when
		boolean included = capturedFilterAccepts(publication);

		// then
		assertThat(included).isTrue();
	}

	private boolean capturedFilterAccepts(EventPublication publication) {
		scheduler.resubmitStalePublications();
		then(failedEventPublications).should().resubmit(optionsCaptor.capture());
		return optionsCaptor.getValue().getFilter().test(publication);
	}
}
