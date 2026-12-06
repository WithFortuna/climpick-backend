-- =====================================================================
-- 쓰기 요청 멱등키 (공용)
--
-- Idempotency-Key 헤더가 붙은 쓰기 요청의 재전송을 업무 코드 앞에서 끝내기 위한 테이블이다.
-- 선점은 (user_id, idempotency_key) 유니크 제약이 한다 — 애플리케이션 선조회는 커밋 전 동시 재전송에
-- 뚫리므로 INSERT 의 유니크 위반이 곧 "이미 처리 중" 판정이다.
-- 완료된 행은 최종 응답 바이트를 담고, 같은 지문의 재전송에 그대로 재생된다. 보관 기간이 지나면 배치가 지운다.
-- 응답이 저장 상한을 넘으면 본문 없이 상태 코드만 남긴다. 성공한 요청의 키를 풀면 재전송이 업무를 다시 실행한다.
-- =====================================================================
CREATE TABLE idempotency_keys
(
    idempotency_key_id    BIGINT       NOT NULL AUTO_INCREMENT,
    user_id               BIGINT       NOT NULL,
    idempotency_key       VARCHAR(64)  NOT NULL,
    request_fingerprint   CHAR(64)     NOT NULL COMMENT '메서드·경로·쿼리·본문의 SHA-256',
    status                VARCHAR(16)  NOT NULL COMMENT 'IN_PROGRESS / COMPLETED',
    lease_until           DATETIME(6)  NOT NULL COMMENT 'IN_PROGRESS 점유 만료. 지나면 재전송이 넘겨받는다',
    response_status       INT          NULL,
    response_content_type VARCHAR(100) NULL,
    response_body         MEDIUMTEXT   NULL,
    response_body_omitted BOOLEAN      NOT NULL DEFAULT FALSE COMMENT '응답이 저장 상한을 넘어 상태 코드만 남겼다',
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (idempotency_key_id),
    CONSTRAINT uq_idempotency_keys_user_key UNIQUE (user_id, idempotency_key),
    KEY idx_idempotency_keys_created_at (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
