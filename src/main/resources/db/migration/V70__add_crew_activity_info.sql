-- =========================================================
-- 크루 활동 정보
-- 크루마다 주 활동 암장·활동 요일(복수)·활동 시간대·난이도 범위를 갖는다.
-- 지역은 별도 컬럼 없이 주 활동 암장의 region 에서 파생한다.
-- main_gym_id·min/max_standard_difficulty_id 는 다른 모듈 참조이므로
-- FK 없이 식별자만 보관한다 (모듈 경계 규칙, V53 과 동일).
-- 기존 크루는 활동 정보가 없으므로 모두 NULL 허용이며, 생성 API 에서만 필수로 받는다.
-- =========================================================
ALTER TABLE crews
    ADD COLUMN main_gym_id                BIGINT      NULL AFTER capacity,
    ADD COLUMN activity_time_slot         VARCHAR(20) NULL AFTER main_gym_id,
    ADD COLUMN min_standard_difficulty_id BIGINT      NULL AFTER activity_time_slot,
    ADD COLUMN max_standard_difficulty_id BIGINT      NULL AFTER min_standard_difficulty_id;

-- 후속 크루 탐색의 지역 필터(암장 join)용
CREATE INDEX idx_crews_main_gym_id ON crews (main_gym_id);

CREATE TABLE crew_activity_days
(
    crew_id     BIGINT      NOT NULL,
    day_of_week VARCHAR(10) NOT NULL,
    PRIMARY KEY (crew_id, day_of_week),
    CONSTRAINT fk_crew_activity_days_crew FOREIGN KEY (crew_id) REFERENCES crews (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
