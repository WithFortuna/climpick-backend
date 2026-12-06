-- ===== 암장별 홀드 색(Gym Hold Color) =====
-- 암장마다 사용하는 홀드 색을 정의한다. (sector / gym_difficulty 와 동일하게 gym 종속)
CREATE TABLE gym_hold_colors
(
    gym_hold_color_id BIGINT      NOT NULL AUTO_INCREMENT,
    gym_id            BIGINT      NOT NULL,
    name              VARCHAR(50) NOT NULL,
    hex_code          VARCHAR(7),
    sort_order        INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (gym_hold_color_id),
    CONSTRAINT fk_gym_hold_color_gym FOREIGN KEY (gym_id) REFERENCES climbing_gyms (gym_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- problems 에 홀드 색 FK 추가 (sector_id / gym_difficulty_id 와 동일한 분류 축)
ALTER TABLE problems
    ADD COLUMN gym_hold_color_id BIGINT NOT NULL AFTER gym_difficulty_id,
    ADD CONSTRAINT fk_problem_hold_color
        FOREIGN KEY (gym_hold_color_id) REFERENCES gym_hold_colors (gym_hold_color_id);
