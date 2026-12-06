-- SYSTEM-005: 문제 등록의 섹터/난이도 독립화.
-- 문제는 암장에 직접 소속되고(gym_id NOT NULL), 섹터·난이도 분류는 선택값이 된다.
-- 홀드 색은 필수 분류 축으로 유지된다. 기존 행의 gym_id 는 필수인 홀드 색의 소속 암장으로 백필한다.
ALTER TABLE problems
    ADD COLUMN gym_id BIGINT NULL AFTER problem_id;

UPDATE problems p
    JOIN gym_hold_colors ghc ON ghc.gym_hold_color_id = p.gym_hold_color_id
SET p.gym_id = ghc.gym_id;

ALTER TABLE problems
    MODIFY COLUMN gym_id BIGINT NOT NULL,
    MODIFY COLUMN sector_id BIGINT NULL,
    MODIFY COLUMN gym_difficulty_id BIGINT NULL,
    ADD CONSTRAINT fk_problem_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id);
