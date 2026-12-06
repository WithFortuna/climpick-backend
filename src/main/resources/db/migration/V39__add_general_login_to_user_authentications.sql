-- 일반(이메일+비밀번호) 로그인 지원. 소셜/일반 자격증명을 login_type 으로 구분해 한 테이블에 보관한다.
ALTER TABLE user_authentications
    ADD COLUMN login_type VARCHAR(20) NOT NULL DEFAULT 'SOCIAL',
    ADD COLUMN email VARCHAR(255) NULL,
    ADD COLUMN password_hash VARCHAR(60) NULL,
    MODIFY COLUMN social_provider VARCHAR(20) NULL,
    MODIFY COLUMN social_user_id VARCHAR(255) NULL,
    ADD CONSTRAINT uk_user_authentications_email UNIQUE (email);
