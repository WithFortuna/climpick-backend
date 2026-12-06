package com.limbing.limbing.common.web.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;

import java.sql.SQLIntegrityConstraintViolationException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Acquired;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.InProgress;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Mismatch;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.Replay;
import com.limbing.limbing.common.web.idempotency.IdempotencyReservation.ReplayWithoutBody;

@ExtendWith(MockitoExtension.class)
@DisplayName("IdempotencyReservationService 단위 테스트")
class IdempotencyReservationServiceTest {

    private static final Long USER_ID = 1L;
    private static final String KEY = "k-1";
    private static final String FINGERPRINT = "f".repeat(64);
    private static final Instant NOW = Instant.parse("2026-10-17T10:00:00Z");
    private static final IdempotencyProperties PROPERTIES = new IdempotencyProperties(
            true, 64, Duration.ofSeconds(30), Duration.ofHours(24), 1024, 100);

    @Mock
    private IdempotencyKeyStore store;

    @Test
    @DisplayName("키가 비어 있으면 INSERT 로 선점한다")
    void shouldAcquire_whenKeyIsFree() {
        given(store.insert(USER_ID, KEY, FINGERPRINT, NOW.plusSeconds(30))).willReturn(10L);

        IdempotencyReservation reservation = service().reserve(USER_ID, KEY, FINGERPRINT, NOW);

        assertThat(reservation).isEqualTo(new Acquired(10L));
        then(store).should(never()).find(any(), any());
    }

    @Test
    @DisplayName("완료된 같은 요청이면 저장된 응답을 재생한다")
    void shouldReplay_whenSameRequestCompleted() {
        given(store.insert(any(), any(), any(), any())).willThrow(duplicate());
        IdempotencyKey completed = key(FINGERPRINT, NOW.minusSeconds(10));
        ReflectionTestUtils.setField(completed, "status", IdempotencyKey.Status.COMPLETED);
        ReflectionTestUtils.setField(completed, "responseStatus", 200);
        ReflectionTestUtils.setField(completed, "responseContentType", "application/json");
        ReflectionTestUtils.setField(completed, "responseBody", "{\"ok\":true}");
        given(store.find(USER_ID, KEY)).willReturn(Optional.of(completed));

        IdempotencyReservation reservation = service().reserve(USER_ID, KEY, FINGERPRINT, NOW);

        assertThat(reservation).isEqualTo(new Replay(200, "application/json", "{\"ok\":true}"));
    }

    @Test
    @DisplayName("같은 키에 다른 지문이면 키 재사용이다")
    void shouldReportMismatch_whenFingerprintDiffers() {
        given(store.insert(any(), any(), any(), any())).willThrow(duplicate());
        given(store.find(USER_ID, KEY)).willReturn(Optional.of(key("other".repeat(16), NOW.plusSeconds(20))));

        assertThat(service().reserve(USER_ID, KEY, FINGERPRINT, NOW)).isEqualTo(new Mismatch());
    }

    @Test
    @DisplayName("최초 요청이 점유 기간 안에 처리 중이면 진행 중으로 본다")
    void shouldReportInProgress_whenLeaseStillValid() {
        given(store.insert(any(), any(), any(), any())).willThrow(duplicate());
        given(store.find(USER_ID, KEY)).willReturn(Optional.of(key(FINGERPRINT, NOW.plusSeconds(20))));

        assertThat(service().reserve(USER_ID, KEY, FINGERPRINT, NOW)).isEqualTo(new InProgress());
        then(store).should(never()).takeOverExpiredLease(any(), any(), any());
    }

    @Test
    @DisplayName("점유가 만료된 IN_PROGRESS 행은 조건부 UPDATE 로 넘겨받는다")
    void shouldTakeOver_whenLeaseExpired() {
        given(store.insert(any(), any(), any(), any())).willThrow(duplicate());
        IdempotencyKey stale = key(FINGERPRINT, NOW.minusSeconds(1));
        ReflectionTestUtils.setField(stale, "id", 7L);
        given(store.find(USER_ID, KEY)).willReturn(Optional.of(stale));
        given(store.takeOverExpiredLease(7L, NOW, NOW.plusSeconds(30))).willReturn(true);

        assertThat(service().reserve(USER_ID, KEY, FINGERPRINT, NOW)).isEqualTo(new Acquired(7L));
    }

    @Test
    @DisplayName("만료된 점유를 다른 재전송이 먼저 넘겨받았으면 진행 중이다")
    void shouldReportInProgress_whenTakeOverLost() {
        given(store.insert(any(), any(), any(), any())).willThrow(duplicate());
        IdempotencyKey stale = key(FINGERPRINT, NOW.minusSeconds(1));
        ReflectionTestUtils.setField(stale, "id", 7L);
        given(store.find(USER_ID, KEY)).willReturn(Optional.of(stale));
        given(store.takeOverExpiredLease(eq(7L), any(), any())).willReturn(false);

        assertThat(service().reserve(USER_ID, KEY, FINGERPRINT, NOW)).isEqualTo(new InProgress());
    }

    @Test
    @DisplayName("INSERT 실패 뒤 행이 사라졌으면(소유자가 5xx 로 풀음) 한 번 더 선점을 시도한다")
    void shouldRetryInsert_whenRowReleasedBetweenInsertAndFind() {
        given(store.insert(any(), any(), any(), any())).willThrow(duplicate()).willReturn(11L);
        given(store.find(USER_ID, KEY)).willReturn(Optional.empty());

        assertThat(service().reserve(USER_ID, KEY, FINGERPRINT, NOW)).isEqualTo(new Acquired(11L));
    }

    @Test
    @DisplayName("멱등키와 무관한 제약 위반은 멱등 충돌로 오인하지 않고 그대로 올린다")
    void shouldPropagate_whenViolationIsNotTheIdempotencyUniqueKey() {
        DataIntegrityViolationException other = new DataIntegrityViolationException("fk",
                new SQLIntegrityConstraintViolationException("fk_something fails", "23000", 1452));
        given(store.insert(any(), any(), any(), any())).willThrow(other);

        assertThatThrownBy(() -> service().reserve(USER_ID, KEY, FINGERPRINT, NOW)).isSameAs(other);
    }

    @Test
    @DisplayName("응답이 상한보다 크면 키를 풀지 않고 상태 코드만 남겨 완료 처리한다")
    void shouldCompleteWithoutBody_whenResponseTooLarge() {
        // when
        service().complete(5L, 200, "application/json", new byte[2048]);

        // then
        then(store).should().completeWithoutBody(5L, 200);
        then(store).should(never()).release(any());
        then(store).should(never()).complete(any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("본문 없이 완료된 같은 요청이면 상태 코드만 재생한다")
    void shouldReplayWithoutBody_whenCompletedWithBodyOmitted() {
        // given
        given(store.insert(any(), any(), any(), any())).willThrow(duplicate());
        IdempotencyKey completed = key(FINGERPRINT, NOW.minusSeconds(10));
        ReflectionTestUtils.setField(completed, "status", IdempotencyKey.Status.COMPLETED);
        ReflectionTestUtils.setField(completed, "responseStatus", 200);
        ReflectionTestUtils.setField(completed, "responseBodyOmitted", true);
        given(store.find(USER_ID, KEY)).willReturn(Optional.of(completed));

        // when
        IdempotencyReservation reservation = service().reserve(USER_ID, KEY, FINGERPRINT, NOW);

        // then
        assertThat(reservation).isEqualTo(new ReplayWithoutBody(200));
    }

    @Test
    @DisplayName("완료 기록이 실패해도 재시도하거나 키를 풀지 않는다")
    void shouldNotRetryOrRelease_whenCompletionFails() {
        // given
        willThrow(new IllegalStateException("db down")).given(store).complete(any(), anyInt(), any(), any());

        // when
        service().complete(5L, 200, "application/json", new byte[10]);

        // then
        then(store).should().complete(eq(5L), eq(200), eq("application/json"), any());
        then(store).should(never()).release(any());
    }

    private IdempotencyReservationService service() {
        return new IdempotencyReservationService(store, PROPERTIES);
    }

    private static IdempotencyKey key(String fingerprint, Instant leaseUntil) {
        return IdempotencyKey.reserve(USER_ID, KEY, fingerprint, leaseUntil);
    }

    private static DataIntegrityViolationException duplicate() {
        return new DataIntegrityViolationException("dup", new SQLIntegrityConstraintViolationException(
                "Duplicate entry '1-k-1' for key 'idempotency_keys." + IdempotencyKey.UNIQUE_KEY + "'", "23000", 1062));
    }
}
