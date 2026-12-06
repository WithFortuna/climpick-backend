package com.limbing.limbing.common.events;

import java.time.Duration;
import java.time.Instant;

import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/**
 * [INTERNAL] FAILED 로 전이된 event publication 을 주기 재발행한다 (재기동 일괄 재발행 대체 — config/database.yml 참조).
 */
@Component
@RequiredArgsConstructor
class EventPublicationResubmitScheduler {

	// FAILED 전이(staleness 모니터) 직후 곧바로 집지 않는 추가 유예.
	private static final Duration MIN_AGE = Duration.ofMinutes(10);

	// staleness 판정 기준이 마지막 상태 변경 시각이 아니라 publication_date 라, 방금 재발행한 건도
	// 다음 모니터 주기에 곧바로 FAILED 로 되돌아온다. 마지막 재발행 이후 이 시간이 지나지 않았으면
	// 아직 실행 중으로 보고 건너뛴다 — 없으면 완료될 때까지 매 주기 다시 태우는 루프가 된다.
	private static final Duration RESUBMISSION_COOL_DOWN = Duration.ofMinutes(10);

	private static final int BATCH_SIZE = 100;

	// RESUBMITTED 상태가 이 수 이상이면 이번 sweep 을 통째로 건너뛴다.
	private static final int MAX_IN_FLIGHT = 50;

	private static final ResubmissionOptions OPTIONS = ResubmissionOptions.defaults()
		.withMinAge(MIN_AGE)
		.withBatchSize(BATCH_SIZE)
		.withMaxInFlight(MAX_IN_FLIGHT)
		.withFilter(EventPublicationResubmitScheduler::isNotRecentlyResubmitted);

	private final FailedEventPublications failedEventPublications;

	// FAILED 만 대상으로 하므로 실행 중(PROCESSING)인 publication 은 가로채지 않는다. 발행 직전
	// STATUS != 'RESUBMITTED' 조건의 원자적 UPDATE 로 선점하므로 Blue-Green 두 인스턴스가 동시에
	// sweep 해도 한쪽만 태운다. 그래도 리스너 멱등성 요구는 그대로다 — 재발행 자체는 일어난다.
	@Scheduled(fixedDelayString = "${common.event-resubmit.interval-ms:300000}")
	@SchedulerLock(name = "event-publication-resubmit", lockAtMostFor = "PT10M", lockAtLeastFor = "PT2M")
	void resubmitStalePublications() {
		failedEventPublications.resubmit(OPTIONS);
	}

	private static boolean isNotRecentlyResubmitted(EventPublication publication) {
		Instant lastResubmission = publication.getLastResubmissionDate();
		return lastResubmission == null
			|| lastResubmission.isBefore(Instant.now().minus(RESUBMISSION_COOL_DOWN));
	}
}
