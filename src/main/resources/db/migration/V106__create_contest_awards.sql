-- 화제의 클라이머 회차별 수상(1~3위). UNIQUE(uk_contest_award_round_rank)가 정산 재실행에도 같은 순위 수상이 중복되지 않게 막는다.
-- 모듈 간 FK 는 두지 않는다(파기 순서 의존 제거). final_rank 는 정산이 확정한 전체 순위로, 정산 전·제외 후보는 NULL 이다.
CREATE TABLE contest_awards
(
    contest_award_id BIGINT       NOT NULL AUTO_INCREMENT,
    contest_round_id BIGINT       NOT NULL,
    user_id          BIGINT       NOT NULL,
    contest_entry_id BIGINT       NOT NULL,
    award_rank       TINYINT      NOT NULL,
    vote_count       BIGINT       NOT NULL,
    created_at       TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (contest_award_id),
    UNIQUE KEY uk_contest_award_round_rank (contest_round_id, award_rank),
    KEY idx_contest_award_user (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

ALTER TABLE contest_entries
    ADD COLUMN final_rank INT NULL,
    ADD INDEX idx_contest_entry_round_final_rank (contest_round_id, final_rank);
