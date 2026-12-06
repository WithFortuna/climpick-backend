-- 서비스가 관리하는 색 코드.
--
-- hex 는 암장마다 다르게 찍히지만(컬러피커가 같은 빨강도 미세하게 다른 값을 뱉는다) 그 색을
-- "무슨 색으로 볼지"는 닫힌 어휘로 관리해야 암장을 가로질러 묶을 수 있다. 시스템이 hex 에서
-- 추론할 수 없으므로 관리자가 검수에서 지정하고, 어휘 자체도 관리자가 늘린다.
--
-- default_hex_code 는 암장 생성 시 기본 체계를 깔 때만 쓴다. 그 뒤로는 암장이 자기 hex 를 갖는다.
CREATE TABLE color_codes
(
    color_code_id    BIGINT      NOT NULL AUTO_INCREMENT,
    code             VARCHAR(20) NOT NULL,
    name             VARCHAR(20) NOT NULL,
    default_hex_code VARCHAR(7)  NOT NULL,
    sort_order       INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (color_code_id),
    CONSTRAINT uk_color_code_code UNIQUE (code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

INSERT INTO color_codes (code, name, default_hex_code, sort_order)
VALUES ('RED', '빨강', '#FF0000', 0),
       ('ORANGE', '주황', '#FF8000', 1),
       ('YELLOW', '노랑', '#FFD400', 2),
       ('GREEN', '초록', '#00A652', 3),
       ('MINT', '민트', '#3EB489', 4),
       ('BLUE', '파랑', '#0066FF', 5),
       ('NAVY', '남색', '#1B1464', 6),
       ('PURPLE', '보라', '#8E44AD', 7),
       ('PINK', '분홍', '#FF6FA5', 8),
       ('BROWN', '갈색', '#8B4513', 9),
       ('GRAY', '회색', '#9E9E9E', 10),
       ('WHITE', '흰색', '#FFFFFF', 11),
       ('BLACK', '검정', '#000000', 12);

-- 암장 항목이 어느 색 코드로 분류되는지. 관리자가 확정하며 채우므로 그 전까지는 NULL 이다.
-- 기본 체계로 깔린 항목은 생성 시점에 채워진다.
ALTER TABLE gym_difficulties
    ADD COLUMN color_code_id BIGINT NULL AFTER label,
    ADD CONSTRAINT fk_gym_difficulty_color_code
        FOREIGN KEY (color_code_id) REFERENCES color_codes (color_code_id);

ALTER TABLE gym_hold_colors
    ADD COLUMN color_code_id BIGINT NULL AFTER hex_code,
    ADD CONSTRAINT fk_gym_hold_color_color_code
        FOREIGN KEY (color_code_id) REFERENCES color_codes (color_code_id);
