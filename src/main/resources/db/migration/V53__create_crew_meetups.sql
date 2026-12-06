-- =========================================================
-- 크루 번개 모임
-- 크루원이 일시·암장·난이도 범위를 정해 번개를 열고, 크루원이 참여한다.
-- host_user_id·gym_id·min/max_standard_difficulty_id 는 다른 모듈 참조이므로
-- FK 없이 식별자만 보관한다 (모듈 경계 규칙, V46 user_id 와 동일).
-- 참여 취소는 행 삭제로 처리하므로 participants 에는 상태 컬럼을 두지 않고,
-- (meetup_id, user_id) 유니크 제약으로 중복 참여를 DB 레벨에서 차단한다.
-- =========================================================
CREATE TABLE crew_meetups
(
    id                         BIGINT       NOT NULL AUTO_INCREMENT,
    crew_id                    BIGINT       NOT NULL,
    host_user_id               BIGINT       NOT NULL,
    gym_id                     BIGINT       NOT NULL,
    title                      VARCHAR(50)  NOT NULL,
    meet_at                    TIMESTAMP    NOT NULL,
    min_standard_difficulty_id BIGINT       NOT NULL,
    max_standard_difficulty_id BIGINT       NOT NULL,
    capacity                   INT          NOT NULL,
    caption                    VARCHAR(150) NULL,
    status                     VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at                 TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_crew_meetups_crew_status_meet_at (crew_id, status, meet_at),
    CONSTRAINT fk_crew_meetups_crew FOREIGN KEY (crew_id) REFERENCES crews (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE crew_meetup_participants
(
    id         BIGINT    NOT NULL AUTO_INCREMENT,
    meetup_id  BIGINT    NOT NULL,
    user_id    BIGINT    NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_crew_meetup_participants_meetup_user UNIQUE (meetup_id, user_id),
    KEY idx_crew_meetup_participants_user (user_id),
    CONSTRAINT fk_crew_meetup_participants_meetup FOREIGN KEY (meetup_id) REFERENCES crew_meetups (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
