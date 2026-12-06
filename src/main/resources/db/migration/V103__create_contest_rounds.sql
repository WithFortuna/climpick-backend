-- 화제의 클라이머 주간 회차. 한 회차 = 모집 주 + 투표 주(voting_week_start, KST 월요일).
-- 투표 주가 UNIQUE 라 스케줄러·시작 API 가 겹쳐도 같은 주 회차는 하나만 생긴다.
CREATE TABLE contest_rounds
(
    contest_round_id  BIGINT       NOT NULL AUTO_INCREMENT,
    voting_week_start DATE         NOT NULL,
    recruit_starts_at TIMESTAMP(6) NOT NULL,
    recruit_ends_at   TIMESTAMP(6) NOT NULL,
    voting_starts_at  TIMESTAMP(6) NOT NULL,
    voting_ends_at    TIMESTAMP(6) NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    settled_at        TIMESTAMP(6) NULL,
    created_at        TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (contest_round_id),
    UNIQUE KEY uk_contest_round_voting_week (voting_week_start),
    KEY idx_contest_round_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
