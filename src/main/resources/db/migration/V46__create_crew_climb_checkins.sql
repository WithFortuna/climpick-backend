-- =========================================================
-- CREW-006 오늘의 등반 (크루 등반 인증)
-- 크루원이 앱 카메라로 촬영한 인증 사진을 저장한다.
-- checked_in_at 은 서버 수신 시각(UTC)으로, 사진에 각인되는 값과 동일하다.
-- user_id 는 다른 모듈 참조이므로 FK 없이 식별자만 보관한다 (모듈 경계 규칙).
-- =========================================================
CREATE TABLE crew_climb_checkins
(
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    crew_id       BIGINT        NOT NULL,
    user_id       BIGINT        NOT NULL,
    image_url     VARCHAR(2083) NOT NULL,
    caption       VARCHAR(150)  NULL,
    status        VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    checked_in_at TIMESTAMP     NOT NULL,
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_crew_climb_checkins_crew_status_checked_in (crew_id, status, checked_in_at),
    KEY idx_crew_climb_checkins_crew_user_checked_in (crew_id, user_id, checked_in_at),
    CONSTRAINT fk_crew_climb_checkins_crew FOREIGN KEY (crew_id) REFERENCES crews (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
