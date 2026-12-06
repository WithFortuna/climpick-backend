-- 화제의 클라이머 투표. UNIQUE(uk_contest_vote_round_voter_slot)로 (회차, 투표자)당 slot 중복을 DB 가 막는다. slot 의 1..N 범위와 표 수는 코드의 contest.votes-per-round 가 정한다.
-- 모듈 간 FK 는 두지 않는다(파기 순서 의존 제거). 같은 후보에는 한 번만 투표(uk_contest_vote_entry_voter)한다.
-- 후보 소유자가 파기되면 받은 표는 지우지 않고 status = VOIDED 로 남긴다: 투표 보상은 회수하지 않으므로 slot 도 소모된 채로 둬야
-- 같은 회차에서 표를 다시 던져 보상을 또 받는 것을 막는다. reward_amount 는 적립 당시 금액으로, 되돌리기 회수에 쓴다.
CREATE TABLE contest_votes
(
    contest_vote_id  BIGINT       NOT NULL AUTO_INCREMENT,
    contest_round_id BIGINT       NOT NULL,
    contest_entry_id BIGINT       NOT NULL,
    voter_user_id    BIGINT       NOT NULL,
    slot             TINYINT      NOT NULL,
    status           VARCHAR(10)  NOT NULL,
    reward_amount    BIGINT       NOT NULL,
    created_at       TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (contest_vote_id),
    UNIQUE KEY uk_contest_vote_entry_voter (contest_entry_id, voter_user_id),
    UNIQUE KEY uk_contest_vote_round_voter_slot (contest_round_id, voter_user_id, slot),
    KEY idx_contest_vote_voter (voter_user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
