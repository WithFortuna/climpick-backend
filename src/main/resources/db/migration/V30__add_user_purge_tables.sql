-- 회원 탈퇴 30일 경과 후 파기 파이프라인
-- 스케줄러가 유예기간 경과 유저를 claim(DELETED→PURGING)하며 outbox 에 fan-out 요청을 적재하고,
-- 각 모듈 리스너가 자기 데이터를 정리한 뒤 ack 를 남긴다. 전원 ack 되면 finalizer 가 관계·인증을 삭제하고 users 행을 익명화한다.

-- 파기 fan-out 요청 outbox (Transactional Outbox)
CREATE TABLE user_purge_outbox
(
    outbox_id        BIGINT      NOT NULL AUTO_INCREMENT,
    user_id          BIGINT      NOT NULL,
    status           VARCHAR(20) NOT NULL,
    publish_attempts INT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (outbox_id),
    INDEX idx_user_purge_outbox_status_updated_at (status, updated_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- 모듈별 데이터 정리 완료 확인(ack). (user_id, module) 유니크로 재수신 멱등성 보장
CREATE TABLE user_purge_acks
(
    ack_id     BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    module     VARCHAR(20) NOT NULL,
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ack_id),
    CONSTRAINT uq_user_purge_acks_user_module UNIQUE (user_id, module)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- 스케줄러 claim 쿼리(account_status = 'DELETED' AND deleted_at <= threshold) 풀스캔 방지
ALTER TABLE users
    ADD INDEX idx_users_account_status_deleted_at (account_status, deleted_at);

-- account_status CHECK 제약에 파기 상태(PURGING/PURGED)를 허용한다
-- (V8 에서 만든 제약은 이 값을 몰라 claim UPDATE·익명화 UPDATE 를 거부한다).
ALTER TABLE users DROP CHECK chk_users_account_status;
ALTER TABLE users
    ADD CONSTRAINT chk_users_account_status
        CHECK (account_status IS NULL OR account_status IN ('ACTIVE', 'SUSPENDED', 'DELETED', 'PURGING', 'PURGED'));
