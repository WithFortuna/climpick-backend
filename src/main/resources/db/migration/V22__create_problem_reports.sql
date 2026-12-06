-- 문제 outdated 제보(GYM-006). 사용자당 문제당 1건만 허용(유니크).
CREATE TABLE problem_reports
(
    problem_report_id BIGINT    NOT NULL AUTO_INCREMENT,
    problem_id        BIGINT    NOT NULL,
    user_id           BIGINT    NOT NULL,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (problem_report_id),
    CONSTRAINT uk_problem_report_user_problem UNIQUE (user_id, problem_id),
    CONSTRAINT fk_problem_report_problem FOREIGN KEY (problem_id) REFERENCES problems (problem_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
