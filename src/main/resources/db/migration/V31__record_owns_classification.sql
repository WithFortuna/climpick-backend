-- 기록-문제 관계 재설계: record 가 분류를 자체 보유하고, problem 링크는 완전분류일 때만 갖는다.
-- (1) records 에 분류 컬럼(gym/sector/difficulty/holdColor)을 추가하고 연결된 문제로부터 백필한다.
-- (2) problem_id 를 NULL 허용으로 완화한다. NULL = "아직 특정 루트로 귀속 불가".
-- (3) climb_date 는 시기(세대) 판정의 기준이므로 NOT NULL 로 강제한다. (GYM-006)
-- (4) 부분분류(섹터/난이도 없는) 문제는 더 이상 존재하지 않는다 — 링크 해제 후 제거하고
--     problems.sector_id / gym_difficulty_id 의 NOT NULL 을 복원한다. (V23 완화 롤백)
ALTER TABLE records
    ADD COLUMN gym_id BIGINT NULL AFTER problem_id,
    ADD COLUMN sector_id BIGINT NULL AFTER gym_id,
    ADD COLUMN gym_difficulty_id BIGINT NULL AFTER sector_id,
    ADD COLUMN gym_hold_color_id BIGINT NULL AFTER gym_difficulty_id;

UPDATE records r
    JOIN problems p ON p.problem_id = r.problem_id
SET r.gym_id            = p.gym_id,
    r.sector_id         = p.sector_id,
    r.gym_difficulty_id = p.gym_difficulty_id,
    r.gym_hold_color_id = p.gym_hold_color_id;

UPDATE records
SET climb_date = DATE(created_at)
WHERE climb_date IS NULL;

ALTER TABLE records
    MODIFY COLUMN problem_id BIGINT NULL,
    MODIFY COLUMN gym_id BIGINT NOT NULL,
    MODIFY COLUMN gym_hold_color_id BIGINT NOT NULL,
    MODIFY COLUMN climb_date DATE NOT NULL,
    ADD CONSTRAINT fk_record_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id),
    ADD CONSTRAINT fk_record_sector FOREIGN KEY (sector_id) REFERENCES sectors (sector_id),
    ADD CONSTRAINT fk_record_gym_difficulty FOREIGN KEY (gym_difficulty_id) REFERENCES gym_difficulties (gym_difficulty_id),
    ADD CONSTRAINT fk_record_gym_hold_color FOREIGN KEY (gym_hold_color_id) REFERENCES gym_hold_colors (gym_hold_color_id),
    ADD INDEX idx_record_gym_hold_color (gym_id, gym_hold_color_id),
    ADD INDEX idx_record_gym_sector (gym_id, sector_id);

-- 부분분류 문제 정리: 기록의 분류는 위에서 이미 record 로 내려받았으므로 링크만 끊는다.
UPDATE records r
    JOIN problems p ON p.problem_id = r.problem_id
SET r.problem_id = NULL
WHERE p.sector_id IS NULL
   OR p.gym_difficulty_id IS NULL;

DELETE pr
FROM problem_reports pr
    JOIN problems p ON p.problem_id = pr.problem_id
WHERE p.sector_id IS NULL
   OR p.gym_difficulty_id IS NULL;

DELETE
FROM problems
WHERE sector_id IS NULL
   OR gym_difficulty_id IS NULL;

ALTER TABLE problems
    MODIFY COLUMN sector_id BIGINT NOT NULL,
    MODIFY COLUMN gym_difficulty_id BIGINT NOT NULL;
