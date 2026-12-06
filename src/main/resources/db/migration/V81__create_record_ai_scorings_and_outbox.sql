-- COACH-002 AI 스코어링 저장 모델: 기록당 1행의 스코어링 결과 테이블과 요청 발행 outbox.
-- (V1 의 빈 ai_feedbacks·미사용 records.ai_score 정리는 되돌릴 수 없는 DDL 이라 V79 로 분리한다.)

CREATE TABLE record_ai_scorings
(
    scoring_id        BIGINT      NOT NULL AUTO_INCREMENT,
    record_id         BIGINT      NOT NULL,
    status            VARCHAR(20) NOT NULL,
    video_fingerprint CHAR(64)    NOT NULL,
    scores            JSON        NULL,
    ai_score          INT         NULL,
    failure_reason    VARCHAR(50) NULL,
    model_version     VARCHAR(50) NULL,
    requested_at      TIMESTAMP   NOT NULL,
    scored_at         TIMESTAMP   NULL,
    updated_at        TIMESTAMP   NOT NULL,
    PRIMARY KEY (scoring_id),
    UNIQUE KEY uq_record_ai_scoring_record (record_id),
    CONSTRAINT fk_record_ai_scoring_record FOREIGN KEY (record_id) REFERENCES records (video_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- AI 스코어링 요청의 RabbitMQ 발행 대기 레코드 (Transactional Outbox)
-- 요청 트랜잭션에서 PENDING 으로 적재 → sweeper 발행 → publisher confirm 으로 PUBLISHED 마킹
CREATE TABLE record_ai_scoring_outbox
(
    outbox_id         BIGINT      NOT NULL AUTO_INCREMENT,
    record_id         BIGINT      NOT NULL,
    video_fingerprint CHAR(64)    NOT NULL,
    payload           JSON        NOT NULL,
    status            VARCHAR(20) NOT NULL,
    publish_attempts  INT         NOT NULL,
    created_at        TIMESTAMP   NOT NULL,
    updated_at        TIMESTAMP   NOT NULL,
    PRIMARY KEY (outbox_id),
    INDEX idx_record_ai_scoring_outbox_status_updated_at (status, updated_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
