-- Credit 지갑. 사용자당 1행이며 잔액 변경은 이 행의 FOR UPDATE 락 아래에서만 일어난다.
CREATE TABLE credit_wallets
(
    user_id    BIGINT       NOT NULL,
    balance    BIGINT       NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT ck_credit_wallet_balance CHECK (balance >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- Credit 원장. 모든 증감이 1행. (type, reference_key) 가 멱등 키다.
-- duplicate_request_count 는 ON DUPLICATE KEY UPDATE 의 삽입/중복 판별용 카운터(convention.md 10).
CREATE TABLE credit_transactions
(
    credit_transaction_id   BIGINT       NOT NULL AUTO_INCREMENT,
    user_id                 BIGINT       NOT NULL,
    type                    VARCHAR(30)  NOT NULL,
    amount                  BIGINT       NOT NULL,
    balance_after           BIGINT       NOT NULL,
    reference_key           VARCHAR(100) NOT NULL,
    duplicate_request_count INT          NOT NULL DEFAULT 0,
    created_at              TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (credit_transaction_id),
    UNIQUE KEY uk_credit_tx_type_ref (type, reference_key),
    INDEX idx_credit_tx_user_created (user_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
