-- 레이팅 소유권 이전: user 모듈의 user_stats.rating_* → rank 모듈의 rank_user_ratings (USER-003 ⑱ⓐ, RANK-003).
--
-- user_stats 의 rating 컬럼은 이번 배포에서 지우지 않는다. Blue-Green 배포가 겹치는 동안 이전 버전 인스턴스가
-- 계속 읽고 쓰기 때문이다. 이 복사 이후 이전 인스턴스가 쓴 값은 여기로 오지 않으므로, 이전 인스턴스가 내려간 뒤
-- 전체 재계산(관리자 트리거)으로 맞춘다.
CREATE TABLE rank_user_ratings
(
    user_id              BIGINT         NOT NULL,
    rating_score         DECIMAL(10, 1) NULL,
    rating_sample_count  INT            NOT NULL DEFAULT 0,
    -- 낙관적 동시성 토큰. 반영 시 `WHERE rating_version = :version` 으로 낡은 계산을 걸러낸다.
    rating_version       BIGINT         NOT NULL DEFAULT 0,
    -- 판정에는 쓰지 않는다. 관측·디버깅용이다.
    rating_calculated_at TIMESTAMP(6)   NULL,
    unmapped_gym_ids     JSON           NULL,
    PRIMARY KEY (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- 리더보드는 rating_score 내림차순 + user_id 오름차순(동순위 표시 순서, 10.1 ③)으로 키셋 페이지네이션한다.
-- 같은 방향의 인덱스가 없으면 페이지마다 전체 정렬(filesort)이 돈다.
CREATE INDEX idx_rank_user_ratings_score_user ON rank_user_ratings (rating_score DESC, user_id);

-- version 을 그대로 옮겨야 진행 중이던 재계산의 비교가 이어진다. 레이팅이 NULL 인 행도 옮긴다.
INSERT INTO rank_user_ratings (user_id, rating_score, rating_sample_count, rating_version, rating_calculated_at,
                               unmapped_gym_ids)
SELECT user_id, rating_score, rating_sample_count, rating_version, rating_calculated_at, unmapped_gym_ids
FROM user_stats;
