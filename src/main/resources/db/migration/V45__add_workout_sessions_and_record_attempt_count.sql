-- =====================================================================
-- 운동 세션 + 시도 횟수 (RECORD-001 ⑫⑭, HISTORY-004 D6·D7)
--
-- 한 번의 운동에서 올린 기록들을 묶는 단위다. 요구사항 명세의 climbing_sessions 를
-- workout_sessions 로 옮겨 적었다 — 세션 안에 운동 시간과 그 시간에 올린 기록이 함께 있다.
--
-- idempotency_key 는 배치 등록의 중복 생성을 DB 에서 막는다. 애플리케이션 선조회는
-- 동시 요청에서 레이스가 나고, 중복 배치는 problems.attempt_count 까지 영구 오염시킨다.
-- 키 스코프를 (user_id, idempotency_key) 로 두어 다른 사용자의 UUID 충돌과 무관하게 한다.
-- =====================================================================
CREATE TABLE workout_sessions
(
    workout_session_id BIGINT       NOT NULL AUTO_INCREMENT,
    user_id            BIGINT       NOT NULL,
    idempotency_key    VARCHAR(36)  NOT NULL,
    gym_id             BIGINT       NOT NULL,
    climb_date         DATE         NOT NULL,
    started_at         TIMESTAMP    NULL,
    ended_at           TIMESTAMP    NULL,
    duration_seconds   INT          NULL,
    created_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (workout_session_id),
    CONSTRAINT uq_workout_sessions_user_idempotency_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT fk_workout_sessions_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_workout_sessions_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- 시도 횟수 (HISTORY-004 D7). 그 문제를 완등하거나 포기하기까지 몇 번 붙었는지다.
-- 기존 기록은 실제 값을 복원할 수 없으므로 전부 1 로 둔다.
-- 플래시는 별도 컬럼 없이 attempt_count = 1 이면서 완등인 경우로 파생 판정한다(D28).
--
-- 세션은 선택이다 — 타이머를 쓰지 않아도 기록 등록은 가능하고, 이때 운동 시간만 집계되지 않는다.
-- client_record_id / display_order 는 배치 등록의 응답 매칭 키와 표시 순서다.
-- 멱등 재요청 시 최초 생성분을 그대로 되돌려주려면 둘 다 저장돼 있어야 한다.
ALTER TABLE records
    ADD COLUMN attempt_count     INT         NOT NULL DEFAULT 1 AFTER climb_result,
    ADD COLUMN workout_session_id BIGINT     NULL AFTER user_id,
    ADD COLUMN client_record_id  VARCHAR(36) NULL AFTER workout_session_id,
    ADD COLUMN display_order     INT         NULL AFTER client_record_id,
    ADD CONSTRAINT uq_records_session_client_record_id UNIQUE (workout_session_id, client_record_id),
    ADD CONSTRAINT fk_records_workout_session FOREIGN KEY (workout_session_id)
        REFERENCES workout_sessions (workout_session_id);
