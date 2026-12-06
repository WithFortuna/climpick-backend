-- =====================================================================
-- 관심 암장 (USER-002 ①, USER-003 ①)
--
-- 명세에는 처음부터 있었지만 테이블이 없어 온보딩에서 아예 받지 못하고 있었다.
-- 최대 3개 제한은 사용자별 규칙이라 애플리케이션에서 강제한다.
-- =====================================================================
CREATE TABLE user_interest_gyms
(
    user_interest_gym_id BIGINT    NOT NULL AUTO_INCREMENT,
    user_id              BIGINT    NOT NULL,
    gym_id               BIGINT    NOT NULL,
    created_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_interest_gym_id),
    CONSTRAINT uq_user_interest_gyms_user_gym UNIQUE (user_id, gym_id),
    CONSTRAINT fk_user_interest_gyms_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_user_interest_gyms_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
