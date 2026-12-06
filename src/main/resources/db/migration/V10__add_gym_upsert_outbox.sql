-- 크롤 업서트 실패 건의 RabbitMQ 발행 대기 레코드 (Transactional Outbox)
-- 실패 시 PENDING 으로 적재 → sweeper 발행 → publisher confirm 으로 PUBLISHED 마킹

CREATE TABLE gym_upsert_outbox
(
    outbox_id        BIGINT       NOT NULL AUTO_INCREMENT,
    payload          JSON         NOT NULL,
    failure_reason   VARCHAR(1000) NULL,
    status           VARCHAR(20)  NOT NULL,
    publish_attempts INT          NOT NULL DEFAULT 0,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (outbox_id),
    INDEX idx_gym_upsert_outbox_status_id (status, outbox_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
