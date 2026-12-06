package com.limbing.limbing.common.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.limbing.limbing.support.IntegrationTestSupport;

/**
 * 재발행 sweep 이 FAILED publication 만 집는지 실제 MySQL(V33 EVENT_PUBLICATION) 위에서 검증한다.
 *
 * <p>LISTENER_ID 는 존재하지 않는 값을 심는다. Modulith 는 리스너를 못 찾으면 호출을 건너뛰고 해당
 * publication 을 다시 FAILED 로 두므로, 실제 리스너 부수효과 없이 선점 여부
 * (COMPLETION_ATTEMPTS·LAST_RESUBMISSION_DATE)만 결정적으로 관찰할 수 있다.
 */
@DisplayName("이벤트 재발행 스케줄러 통합 테스트")
class EventPublicationResubmitIntegrationTest extends IntegrationTestSupport {

	private static final String LOCK_NAME = "event-publication-resubmit";
	private static final String LISTENER_ID = "com.limbing.limbing.NoSuchListener.handle(java.lang.Object)";

	@Autowired
	private EventPublicationResubmitScheduler scheduler;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		// 컨테이너 DB 는 컨텍스트 간 공유되므로 다른 테스트가 남긴 미완료 publication 을 걷어낸다.
		jdbcTemplate.update("DELETE FROM EVENT_PUBLICATION");
	}

	@Test
	@DisplayName("실행 중(PROCESSING)인 publication 은 오래돼도 재발행하지 않는다")
	void shouldNotResubmit_whenPublicationIsProcessing() {
		// given
		UUID id = insertPublication("PROCESSING", hoursAgo(1), null);

		// when
		sweep();

		// then
		Map<String, Object> row = findPublication(id);
		assertThat(row.get("STATUS")).isEqualTo("PROCESSING");
		assertThat(row.get("COMPLETION_ATTEMPTS")).isEqualTo(0);
		assertThat(row.get("LAST_RESUBMISSION_DATE")).isNull();
	}

	@Test
	@DisplayName("FAILED 인 publication 은 선점 후 재발행한다")
	void shouldResubmit_whenPublicationIsFailed() {
		// given
		UUID id = insertPublication("FAILED", hoursAgo(1), null);

		// when
		sweep();

		// then
		Map<String, Object> row = findPublication(id);
		assertThat(row.get("COMPLETION_ATTEMPTS")).isEqualTo(1);
		assertThat(row.get("LAST_RESUBMISSION_DATE")).isNotNull();
	}

	@Test
	@DisplayName("쿨다운(10분) 안에 이미 재발행된 publication 은 FAILED 로 돌아와도 다시 태우지 않는다")
	void shouldNotResubmit_whenAlreadyResubmittedWithinCoolDown() {
		// given
		UUID id = insertPublication("FAILED", hoursAgo(1), Instant.now().minus(Duration.ofMinutes(1)));

		// when
		sweep();

		// then
		Map<String, Object> row = findPublication(id);
		assertThat(row.get("COMPLETION_ATTEMPTS")).isEqualTo(0);
	}

	// @SchedulerLock 의 lockAtLeastFor 동안 직접 호출이 조용히 skip 되므로, 매 호출 전 락을 만료시킨다.
	// DELETE 가 아니라 만료 UPDATE 인 이유: ShedLock 은 INSERT 한 락 이름을 인메모리에 캐시해 이후 UPDATE 경로만
	// 쓰므로, 행을 지우면 그 프로바이더 인스턴스에서는 영영 락을 못 잡는다.
	private void sweep() {
		jdbcTemplate.update(
			"UPDATE shedlock SET lock_until = TIMESTAMPADD(SECOND, -1, UTC_TIMESTAMP(3)) WHERE name = ?", LOCK_NAME);
		scheduler.resubmitStalePublications();
	}

	// 시각은 Hibernate 가 아니라 Modulith 가 쓰고 읽는 컬럼이라 Timestamp.from 규약(JVM 로컬 벽시계)을
	// 그대로 따라야 한다 — utcTimestamp 로 심으면 프레임워크가 읽어들인 값과 시점이 어긋난다.
	private UUID insertPublication(String status, Instant publicationDate, Instant lastResubmissionDate) {
		UUID id = UUID.randomUUID();
		jdbcTemplate.update("""
				INSERT INTO EVENT_PUBLICATION
					(ID, LISTENER_ID, EVENT_TYPE, SERIALIZED_EVENT, PUBLICATION_DATE, COMPLETION_DATE,
					 STATUS, COMPLETION_ATTEMPTS, LAST_RESUBMISSION_DATE)
				VALUES (?, ?, ?, ?, ?, NULL, ?, 0, ?)
				""",
			id.toString(),
			LISTENER_ID,
			SeedEvent.class.getName(),
			"{\"userId\":1,\"delta\":1}",
			Timestamp.from(publicationDate),
			status,
			lastResubmissionDate == null ? null : Timestamp.from(lastResubmissionDate));
		return id;
	}

	private Map<String, Object> findPublication(UUID id) {
		return jdbcTemplate.queryForMap(
			"SELECT STATUS, COMPLETION_ATTEMPTS, LAST_RESUBMISSION_DATE FROM EVENT_PUBLICATION WHERE ID = ?",
			id.toString());
	}

	private static Instant hoursAgo(int hours) {
		return Instant.now().minus(Duration.ofHours(hours));
	}

	public record SeedEvent(Long userId, int delta) {
	}
}
