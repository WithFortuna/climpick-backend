-- GYM-007(난이도 체계 유저 제보) / GYM-008(홀드 체계 유저 제보) 제보 이력.
-- payload 에 제보된 체계 전체(JSON 배열)를 스냅샷으로 저장하고, 확정 시 gym_difficulties / gym_hold_colors 에 반영한다.
-- 요구사항 명세의 gym_hold_reports 는 실제 테이블명 gym_hold_colors 에 맞춰 gym_hold_color_reports 로 구현한다.
CREATE TABLE gym_difficulty_reports
(
    gym_difficulty_report_id BIGINT      NOT NULL AUTO_INCREMENT,
    gym_id                   BIGINT      NOT NULL,
    user_id                  BIGINT      NOT NULL,
    payload                  JSON        NOT NULL,
    status                   VARCHAR(20) NOT NULL,
    reviewer_id              BIGINT      NULL,
    reviewed_at              TIMESTAMP   NULL,
    created_at               TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (gym_difficulty_report_id),
    CONSTRAINT fk_gym_difficulty_report_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE gym_hold_color_reports
(
    gym_hold_color_report_id BIGINT      NOT NULL AUTO_INCREMENT,
    gym_id                   BIGINT      NOT NULL,
    user_id                  BIGINT      NOT NULL,
    payload                  JSON        NOT NULL,
    status                   VARCHAR(20) NOT NULL,
    reviewer_id              BIGINT      NULL,
    reviewed_at              TIMESTAMP   NULL,
    created_at               TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (gym_hold_color_report_id),
    CONSTRAINT fk_gym_hold_color_report_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
