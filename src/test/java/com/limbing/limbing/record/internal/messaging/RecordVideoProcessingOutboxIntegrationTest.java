package com.limbing.limbing.record.internal.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.limbing.limbing.rank.internal.config.RankAchievementAsyncConfig;
import com.limbing.limbing.record.internal.domain.ClimbResult;
import com.limbing.limbing.record.internal.domain.Record;
import com.limbing.limbing.record.internal.domain.RecordClassification;
import com.limbing.limbing.record.internal.domain.RecordProcessingOutbox;
import com.limbing.limbing.record.internal.domain.RecordProcessingOutboxStatus;
import com.limbing.limbing.record.internal.domain.RecordStatus;
import com.limbing.limbing.record.internal.domain.RecordVideoDeletion;
import com.limbing.limbing.record.internal.domain.VideoDeletionStatus;
import com.limbing.limbing.record.internal.domain.WorkoutSessionPlacement;
import com.limbing.limbing.record.internal.dto.ConfirmUploadResponse;
import com.limbing.limbing.record.internal.infra.S3FileStorage;
import com.limbing.limbing.record.internal.repository.RecordProcessingOutboxRepository;
import com.limbing.limbing.record.internal.repository.RecordRepository;
import com.limbing.limbing.record.internal.repository.RecordVideoDeletionRepository;
import com.limbing.limbing.record.internal.service.RecordConfirmService;
import com.limbing.limbing.record.internal.service.RecordProcessingOutboxService;
import com.limbing.limbing.support.AsyncSideEffectSupport;
import com.limbing.limbing.support.IntegrationTestSupport;
import com.limbing.video.core.messaging.RecordVideoProcessCompletedMessage;
import com.limbing.video.core.messaging.RecordVideoProcessConstant;
import com.limbing.video.core.messaging.RecordVideoProcessMessage;

/**
 * 영상 후처리 outbox → RabbitMQ 경로를 Testcontainers 로 end-to-end 검증한다.
 *
 * <p>(1) confirm 트랜잭션에서 상태 전이와 outbox 적재가 원자적으로 커밋되고,
 * (2) sweeper 발행 → publisher confirm 으로 PUBLISHED 마킹되며,
 * (3) DLQ 도착 건이 기록을 FAILED 로 전이하고,
 * (4) 워커의 완료 메시지(타입 헤더 없는 JSON)가 PROCESSING 기록을 COMPLETED 로 반영하며 중복 도착은 스킵하는 것을
 * 실제 broker 왕복으로 검증한다.
 * (재시도/DLX 라우팅 메커니즘 자체는 동일 구성을 쓰는 gym 통합 테스트가 커버한다.)
 */
@DisplayName("영상 후처리 outbox RabbitMQ 통합")
class RecordVideoProcessingOutboxIntegrationTest extends IntegrationTestSupport {

    private static final long USER_ID = 930001L;
    private static final long PROBLEM_ID = 999911L;
    private static final long GYM_ID = 999911L;
    private static final long HOLD_COLOR_ID = 999911L;

    @Autowired
    private RecordConfirmService recordConfirmService;

    @Autowired
    private RecordProcessingOutboxService outboxService;

    @Autowired
    private RecordVideoOutboxPublisher publisher;

    @Autowired
    private RecordProcessingOutboxRepository outboxRepository;

    @Autowired
    private RecordRepository recordRepository;

    @Autowired
    private RecordVideoDeletionRepository recordVideoDeletionRepository;

    @Autowired
    private RabbitTemplate recordVideoRabbitTemplate;

    @Autowired
    private RabbitListenerEndpointRegistry listenerRegistry;

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    @Qualifier(RankAchievementAsyncConfig.RANK_ACHIEVEMENT_EXECUTOR)
    private Executor rankAchievementExecutor;

    @Autowired
    private S3FileStorage s3FileStorage;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void seedReferencedRows() {
        // records 의 FK 대상(user, problem, 분류의 gym/gym_hold_color)만 시딩한다. problems 의 상위 FK 체인은
        // 이 테스트와 무관하므로 같은 커넥션에서 FK 체크를 잠시 끄고 넣는다.
        jdbcTemplate.execute((ConnectionCallback<Void>) con -> {
            try (Statement st = con.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=0");
                st.execute("INSERT IGNORE INTO users (user_id, nickname) VALUES (" + USER_ID + ", 'outbox-it')");
                st.execute("INSERT IGNORE INTO climbing_gyms (gym_id, name) VALUES (" + GYM_ID + ", 'outbox-it-gym')");
                st.execute("INSERT IGNORE INTO gym_hold_colors (gym_hold_color_id, gym_id, hex_code) VALUES ("
                        + HOLD_COLOR_ID + ", " + GYM_ID + ", '#FF0000')");
                st.execute("INSERT IGNORE INTO problems (problem_id, sector_id, gym_difficulty_id) VALUES ("
                        + PROBLEM_ID + ", 1, 1)");
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
    }

    @AfterEach
    void cleanUp() {
        List<Record> records = recordRepository.findAll().stream()
                .filter(record -> Long.valueOf(USER_ID).equals(record.getUserId()))
                .toList();
        // DLQ 최종 실패가 남긴 삭제 예약 행을 records 보다 먼저 지워 FK(fk_video_deletion_record) 에 막히지 않게 한다.
        jdbcTemplate.update(
                "DELETE d FROM record_video_deletions d JOIN records r ON d.record_id = r.video_id WHERE r.user_id = ?",
                USER_ID);
        recordRepository.deleteAll(records);
        outboxRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM problems WHERE problem_id = ?", PROBLEM_ID);
        jdbcTemplate.update("DELETE FROM gym_hold_colors WHERE gym_hold_color_id = ?", HOLD_COLOR_ID);
        jdbcTemplate.update("DELETE FROM climbing_gyms WHERE gym_id = ?", GYM_ID);
        AsyncSideEffectSupport.cleanupAchievementSideEffects(jdbcTemplate, rankAchievementExecutor, List.of(USER_ID));
        // 완료 반영(COMPLETED)은 통계를 갱신해 users 를 FK 로 참조하는 user_stats 행을 남긴다.
        jdbcTemplate.update("DELETE FROM user_stats WHERE user_id = ?", USER_ID);
        jdbcTemplate.update("DELETE FROM users WHERE user_id = ? AND nickname = 'outbox-it'", USER_ID);
    }

    @Test
    @DisplayName("confirm 트랜잭션이 상태 전이(PROCESSING)와 outbox 적재를 함께 커밋한다")
    void confirm이_상태전이와_outbox적재를_원자적으로_커밋한다() {
        // given - 소비자가 S3 를 호출하지 않도록 process 리스너를 멈춘 상태에서
        var processContainer = listenerRegistry
                .getListenerContainer(RecordVideoListenerConstant.PROCESS_LISTENER_ID);
        processContainer.stop();
        try {
            long recordId = savePendingRecord("records/outbox-it-confirm.mp4");

            // when
            recordConfirmService.confirmUpload(USER_ID, recordId);

            // then - 기록은 PROCESSING 으로 전이되고
            assertThat(recordRepository.findById(recordId))
                    .get().extracting(Record::getStatus).isEqualTo(RecordStatus.PROCESSING);

            // then - 같은 커밋으로 outbox 행이 적재되어 있다(스케줄 sweeper 가 먼저 집었어도 무방)
            assertThat(outboxRepository.findAll())
                    .anySatisfy(outbox -> {
                        assertThat(outbox.getRecordId()).isEqualTo(recordId);
                        assertThat(outbox.getObjectKey()).isEqualTo("records/outbox-it-confirm.mp4");
                    });
        } finally {
            outboxRepository.deleteAll();
            processContainer.start();
        }
    }

    @Test
    @DisplayName("동시에 온 두 확정은 둘 다 성공하고 outbox 행은 하나만 생긴다")
    void shouldEnqueueOutboxOnce_whenConfirmedConcurrently() throws Exception {
        // given - 소비자가 S3 를 호출하지 않도록 process 리스너를 멈춘 상태에서
        var processContainer = listenerRegistry
                .getListenerContainer(RecordVideoListenerConstant.PROCESS_LISTENER_ID);
        processContainer.stop();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            long recordId = savePendingRecord("records/outbox-it-concurrent.mp4");

            // given - 첫 확정(A)은 전이·outbox 적재까지 마치고 커밋을 보류한다. 응답이 유실된 뒤
            // 재시도가 첫 요청의 커밋 전에 도착하는 경쟁을 결정적으로 재현하기 위함이다.
            CountDownLatch confirmedLatch = new CountDownLatch(1);
            CountDownLatch commitLatch = new CountDownLatch(1);
            Future<ConfirmUploadResponse> first = executor.submit(() -> transactionTemplate.execute(status -> {
                ConfirmUploadResponse response = recordConfirmService.confirmUpload(USER_ID, recordId);
                confirmedLatch.countDown();
                awaitQuietly(commitLatch);
                return response;
            }));
            assertThat(confirmedLatch.await(10, TimeUnit.SECONDS)).isTrue();

            // when - 두 번째 확정(B)이 A 의 커밋 전에 들어온다
            Future<ConfirmUploadResponse> second = executor.submit(
                    () -> recordConfirmService.confirmUpload(USER_ID, recordId));
            Thread.sleep(500);
            commitLatch.countDown();

            // then - 둘 다 성공하고 상태는 PROCESSING 이다
            assertThat(first.get(10, TimeUnit.SECONDS).status()).isEqualTo(RecordStatus.PROCESSING);
            assertThat(second.get(30, TimeUnit.SECONDS).status()).isEqualTo(RecordStatus.PROCESSING);
            assertThat(recordRepository.findById(recordId))
                    .get().extracting(Record::getStatus).isEqualTo(RecordStatus.PROCESSING);

            // then - 후처리 요청은 한 번만 적재된다
            assertThat(outboxRepository.findAll())
                    .filteredOn(outbox -> outbox.getRecordId().equals(recordId))
                    .hasSize(1);
        } finally {
            executor.shutdownNow();
            outboxRepository.deleteAll();
            processContainer.start();
        }
    }

    @Test
    @DisplayName("outbox PENDING 건이 발행되어 publisher confirm 으로 PUBLISHED 마킹된다")
    void outbox_PENDING건이_발행되고_PUBLISHED로_마킹된다() {
        // given - 존재하지 않는 기록의 작업 요청(소비자는 멱등 스킵하므로 부수효과가 없다)
        outboxService.enqueue(999_999_999L, "records/outbox-it-publish.mp4");

        // when - sweeper 가 PENDING 을 발행한다
        publisher.sweep();

        // then - publisher confirm 왕복으로 PUBLISHED 마킹된다
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(outboxRepository.findAll())
                        .singleElement()
                        .extracting(RecordProcessingOutbox::getStatus)
                        .isEqualTo(RecordProcessingOutboxStatus.PUBLISHED));
    }

    @Test
    @DisplayName("DLQ 도착 건은 PROCESSING 기록을 FAILED 로 전이한다")
    void DLQ도착건은_기록을_FAILED로_전이한다() {
        // given - PROCESSING 상태의 기록
        long recordId = savePendingRecord("records/outbox-it-dlq.mp4");
        Record record = recordRepository.findById(recordId).orElseThrow();
        record.startProcessing();
        recordRepository.save(record);

        // when - 재시도 소진/영구 실패를 본떠 DLQ 로 직접 발행한다
        recordVideoRabbitTemplate.convertAndSend(
                RecordVideoProcessConstant.DLX_EXCHANGE,
                RecordVideoProcessConstant.DLQ_ROUTING_KEY,
                new RecordVideoProcessMessage(recordId, "records/outbox-it-dlq.mp4"));

        // then - DLQ 리스너가 기록을 FAILED 로 전이한다
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(recordRepository.findById(recordId))
                        .get().extracting(Record::getStatus).isEqualTo(RecordStatus.FAILED));

        // then - 같은 트랜잭션으로 원본(+파생 썸네일)과 트랜스코딩 산출물 삭제 예약이 등록된다
        assertThat(recordVideoDeletionRepository.findAllByRecordIdIn(List.of(recordId)))
                .hasSize(2)
                .allSatisfy(deletion -> assertThat(deletion.getStatus()).isEqualTo(VideoDeletionStatus.PENDING))
                .extracting(RecordVideoDeletion::getVideoObjectKey, RecordVideoDeletion::getThumbnailObjectKey)
                .containsExactlyInAnyOrder(
                        tuple("records/outbox-it-dlq.mp4", "test-prefixthumbnails/outbox-it-dlq.jpg"),
                        tuple("records/outbox-it-dlq_web.mp4", null));
    }

    @Test
    @DisplayName("워커 완료 메시지(타입 헤더 없는 JSON)는 PROCESSING 기록을 COMPLETED 로 반영하고 원본 purge 를 예약한다")
    void 완료메시지는_기록을_COMPLETED로_반영한다() {
        // given - PROCESSING 상태의 기록
        String sourceKey = "records/completed-it.mov";
        long recordId = saveProcessingRecord(sourceKey);

        // when - 워커가 보내는 형태 그대로: __TypeId__ 헤더 없이 JSON 본문만 완료 익스체인지로 보낸다
        String body = """
                {"recordId":%d,"sourceKey":"%s","servingKey":"records/completed-it_web.mp4",\
                "thumbnailKey":"test-prefixthumbnails/completed-it.jpg","transcoded":true}""".formatted(recordId, sourceKey);
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        recordVideoRabbitTemplate.send(RecordVideoProcessConstant.COMPLETED_EXCHANGE,
                RecordVideoProcessConstant.COMPLETED_ROUTING_KEY,
                new Message(body.getBytes(StandardCharsets.UTF_8), properties));

        // then - 키로 조립한 공개 URL 과 함께 COMPLETED 로 전이된다
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(recordRepository.findById(recordId)).get()
                        .extracting(Record::getStatus).isEqualTo(RecordStatus.COMPLETED));
        Record completed = recordRepository.findById(recordId).orElseThrow();
        assertThat(completed.getThumbnailUrl())
                .isEqualTo(s3FileStorage.toPublicUrl("test-prefixthumbnails/completed-it.jpg"));

        // then - 트랜스코딩했으므로 원본(+파생 썸네일 없이) purge 가 예약된다
        assertThat(recordVideoDeletionRepository.findAllByRecordIdIn(List.of(recordId)))
                .singleElement()
                .extracting(RecordVideoDeletion::getVideoObjectKey)
                .isEqualTo(sourceKey);
    }

    @Test
    @DisplayName("이미 COMPLETED 인 기록에 같은 완료가 다시 오면 스킵한다(at-least-once 중복)")
    void 중복_완료메시지는_스킵한다() {
        // given - 완료 메시지로 한 번 반영된 기록
        String sourceKey = "records/completed-dup-it.mp4";
        long recordId = saveProcessingRecord(sourceKey);
        RecordVideoProcessCompletedMessage message = new RecordVideoProcessCompletedMessage(
                recordId, sourceKey, sourceKey, "test-prefixthumbnails/completed-dup-it.jpg", false);
        recordVideoRabbitTemplate.convertAndSend(RecordVideoProcessConstant.COMPLETED_EXCHANGE,
                RecordVideoProcessConstant.COMPLETED_ROUTING_KEY, message);
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(recordRepository.findById(recordId)).get()
                        .extracting(Record::getStatus).isEqualTo(RecordStatus.COMPLETED));

        // when - 같은 완료가 다시 도착한다
        recordVideoRabbitTemplate.convertAndSend(RecordVideoProcessConstant.COMPLETED_EXCHANGE,
                RecordVideoProcessConstant.COMPLETED_ROUTING_KEY, message);

        // then - 완료 큐가 비워지고(스킵 = ack) 완료 DLQ 로 가지 않으며, 상태와 삭제 예약(passthrough 라 없음)이 그대로다
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(queueDepth(RecordVideoProcessConstant.COMPLETED_QUEUE)).isZero());
        assertThat(queueDepth(RecordVideoProcessConstant.COMPLETED_DLQ_QUEUE)).isZero();
        assertThat(recordRepository.findById(recordId)).get()
                .extracting(Record::getStatus).isEqualTo(RecordStatus.COMPLETED);
        assertThat(recordVideoDeletionRepository.findAllByRecordIdIn(List.of(recordId))).isEmpty();
    }

    private long queueDepth(String queue) {
        return recordVideoRabbitTemplate.execute(channel -> channel.queueDeclarePassive(queue).getMessageCount());
    }

    private long saveProcessingRecord(String objectKey) {
        long recordId = savePendingRecord(objectKey);
        Record record = recordRepository.findById(recordId).orElseThrow();
        record.startProcessing();
        recordRepository.save(record);
        return recordId;
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private long savePendingRecord(String objectKey) {
        // 시딩된 암장/홀드색을 가리키는 분류. 섹터·난이도는 이 테스트와 무관하므로 비워 FK 검증을 피한다.
        RecordClassification classification =
                new RecordClassification(GYM_ID, null, null, HOLD_COLOR_ID, PROBLEM_ID, false);
        Record record = Record.createPending(USER_ID, classification, WorkoutSessionPlacement.none(), ClimbResult.SUCCESS,
                LocalDate.of(2026, 7, 1), "outbox-it", 1, objectKey);
        return recordRepository.save(record).getId();
    }
}
