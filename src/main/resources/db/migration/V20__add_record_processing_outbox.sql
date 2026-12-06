-- 영상 후처리 작업 요청의 RabbitMQ 발행 대기 레코드 (Transactional Outbox)
-- 업로드 확정(confirm) 트랜잭션에서 PENDING 으로 적재 → sweeper 발행 → publisher confirm 으로 PUBLISHED 마킹

CREATE TABLE record_processing_outbox
(
    outbox_id        BIGINT        NOT NULL AUTO_INCREMENT,
    record_id        BIGINT        NOT NULL,
    object_key       VARCHAR(1024) NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    publish_attempts INT           NOT NULL DEFAULT 0,
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (outbox_id),
    INDEX idx_record_processing_outbox_status_updated_at (status, updated_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
