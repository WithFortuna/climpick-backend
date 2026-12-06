-- 랭크 성취 알림(RANK-008) 저장소. 알림은 "직전 평가가 남긴 스냅샷 < 현재" 일 때만 나간다.
-- 이력 테이블은 두지 않는다. users FK 는 rank_user_ratings(V89) 와 같이 두지 않는다 — rank 는 user 테이블을 모른다.

-- 사용자당 1행. A 티어(rating_score 로 판정)·B 리더보드 구간·D PB 의 직전 평가 값이다.
-- 평가는 이 행을 SELECT ... FOR UPDATE 로 잠가 같은 사용자의 평가를 직렬화한다.
CREATE TABLE rank_achievement_snapshots
(
    user_id          BIGINT         NOT NULL,
    -- 언랭크(표본 0 또는 미산출)면 NULL.
    rating_score     DECIMAL(10, 1) NULL,
    -- 전체 리더보드 순위가 최대 구간(기본 100) 이하일 때만 값이 있다. 초과·언랭크·비ACTIVE 면 NULL.
    leaderboard_rank BIGINT         NULL,
    -- 영상 완등의 통합 난이도 score_value 최고값. 매핑된 영상 완등이 없으면 NULL.
    pb_score_value   INT            NULL,
    -- 성취가 1건 이상 나온 평가마다 +1. 알림 dedup 키({userId}:{seq})의 발생 번호다.
    achievement_seq  BIGINT         NOT NULL DEFAULT 0,
    updated_at       TIMESTAMP(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- C 세그먼트 보드 TOP3 플래그. 스코프 = 암장 × 보드(KOG/PACE_PUSHER/CHAMPION) × 기간(MONTH/YEAR, period_key) × 난이도.
-- Champion 외 보드는 difficulty_key = 0 이다(PK 컬럼은 NULL 불가).
CREATE TABLE rank_segment_standings
(
    gym_id         BIGINT       NOT NULL,
    board          VARCHAR(20)  NOT NULL,
    period_type    VARCHAR(10)  NOT NULL,
    -- MONTH 는 'yyyy-MM', YEAR 는 'yyyy'.
    period_key     VARCHAR(7)   NOT NULL,
    difficulty_key BIGINT       NOT NULL DEFAULT 0,
    user_id        BIGINT       NOT NULL,
    in_top3        BOOLEAN      NOT NULL,
    -- TOP3 에 새로 들어올 때마다 +1. 재진입 알림의 dedup 키 발생 번호다.
    entered_count  INT          NOT NULL DEFAULT 0,
    updated_at     TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (gym_id, board, period_type, period_key, difficulty_key, user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- 스코프 단위 잠금 행. 같은 스코프의 평가를 직렬화한다. standings 행은 아직 없을 수 있어(첫 진입) 잠금 대상으로 쓰지 못한다.
CREATE TABLE rank_segment_scope_locks
(
    gym_id         BIGINT       NOT NULL,
    board          VARCHAR(20)  NOT NULL,
    period_type    VARCHAR(10)  NOT NULL,
    period_key     VARCHAR(7)   NOT NULL,
    difficulty_key BIGINT       NOT NULL DEFAULT 0,
    updated_at     TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (gym_id, board, period_type, period_key, difficulty_key)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
