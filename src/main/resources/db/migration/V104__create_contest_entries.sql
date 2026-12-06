-- 화제의 클라이머 후보(회차별 출품 기록). 모듈 간 FK 는 두지 않는다(파기 순서 의존 제거).
-- 회차당 유저 1명(uk_contest_entry_round_user), 기록은 한 번만 출품(uk_contest_entry_record)한다.
CREATE TABLE contest_entries
(
    contest_entry_id BIGINT       NOT NULL AUTO_INCREMENT,
    contest_round_id BIGINT       NOT NULL,
    user_id          BIGINT       NOT NULL,
    record_id        BIGINT       NOT NULL,
    fee              BIGINT       NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    excluded_reason  VARCHAR(30)  NULL,
    excluded_at      TIMESTAMP(6) NULL,
    vote_count       BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (contest_entry_id),
    UNIQUE KEY uk_contest_entry_round_user (contest_round_id, user_id),
    UNIQUE KEY uk_contest_entry_record (record_id),
    KEY idx_contest_entry_round_rank (contest_round_id, status, vote_count, contest_entry_id),
    KEY idx_contest_entry_user (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
