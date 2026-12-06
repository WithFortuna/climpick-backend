-- 사용자 제재(SYSTEM-003 ④ 사다리)와 탈퇴 신원 원장.
-- 제재는 user_id 에 귀속되며 재가입(복구·새 시작·파기 후 신규 가입) 시 새 user_id 로 이관된다.
-- 원장은 파기로 user_authentications 가 사라진 뒤에도 같은 신원을 알아보기 위한 HMAC 해시만 보관한다.

CREATE TABLE user_sanctions
(
    sanction_id       BIGINT       NOT NULL AUTO_INCREMENT,
    user_id           BIGINT       NOT NULL,
    issued_to_user_id BIGINT       NOT NULL,
    level             VARCHAR(20)  NOT NULL,
    reason            VARCHAR(300) NOT NULL,
    report_id         BIGINT       NULL,
    admin_user_id     BIGINT       NOT NULL,
    starts_at         TIMESTAMP(6) NOT NULL,
    ends_at           TIMESTAMP(6) NULL,
    created_at        TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (sanction_id),
    CONSTRAINT fk_user_sanctions_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT chk_user_sanctions_level
        CHECK (level IN ('WARNING', 'SUSPENDED_7D', 'SUSPENDED_30D', 'BANNED')),
    INDEX idx_user_sanctions_user_created_at (user_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE withdrawn_identities
(
    withdrawn_identity_id         BIGINT       NOT NULL AUTO_INCREMENT,
    login_type                    VARCHAR(20)  NOT NULL,
    social_provider               VARCHAR(20)  NULL,
    identity_hash                 CHAR(64)     NOT NULL,
    old_user_id                   BIGINT       NOT NULL,
    withdrawn_at                  TIMESTAMP(6) NOT NULL,
    ended_by                      VARCHAR(20)  NOT NULL,
    account_status_at_withdrawal  VARCHAR(20)  NOT NULL,
    suspended_until_at_withdrawal TIMESTAMP(6) NULL,
    banned                        BOOLEAN      NOT NULL DEFAULT FALSE,
    sanction_count                INT          NOT NULL DEFAULT 0,
    rejoined_user_id              BIGINT       NULL,
    rejoined_at                   TIMESTAMP(6) NULL,
    created_at                    TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (withdrawn_identity_id),
    CONSTRAINT chk_withdrawn_identities_ended_by CHECK (ended_by IN ('RESTART', 'GRACE_EXPIRED')),
    INDEX idx_withdrawn_identities_hash_created_at (identity_hash, created_at),
    INDEX idx_withdrawn_identities_old_user (old_user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
