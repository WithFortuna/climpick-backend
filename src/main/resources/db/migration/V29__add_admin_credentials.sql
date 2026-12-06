-- 관리자 페이지(ID/PW 로그인) 자격증명.
-- 관리자도 users 의 한 행(role=ADMIN)이며, 이 테이블은 로그인 수단만 보관한다.
CREATE TABLE admin_credentials
(
    admin_credential_id BIGINT       NOT NULL AUTO_INCREMENT,
    user_id             BIGINT       NOT NULL,
    login_id            VARCHAR(50)  NOT NULL,
    password_hash       VARCHAR(60)  NOT NULL,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (admin_credential_id),
    CONSTRAINT uk_admin_credential_login_id UNIQUE (login_id),
    CONSTRAINT uk_admin_credential_user_id UNIQUE (user_id),
    CONSTRAINT fk_admin_credential_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
