-- 기본 체계로 깔린 홀드 색의 색 코드를 메운다.
--
-- V55 이전에 만들어진 암장은 color_code_id 가 없어 표기에 이름이 비어 있다. 그 행들은 기본 체계가
-- color_codes.default_hex_code 리터럴을 그대로 써서 만든 것이므로, hex 가 일치하면 어느 색 코드에서
-- 나왔는지 알 수 있다 — hex 에서 색 이름을 추론하는 것이 아니라 쓰였던 값을 되돌리는 것이다.
--
-- 컬러피커로 고른 hex 는 기본값과 일치하지 않으면 NULL 로 남고, 관리자가 검수에서 정한다.
UPDATE gym_hold_colors h
    JOIN color_codes c ON c.default_hex_code = h.hex_code
SET h.color_code_id = c.color_code_id
WHERE h.color_code_id IS NULL;

-- 난이도는 V54 가 레거시 이름을 전부 label 로 옮겨 색 항목이 없다. 메울 대상이 없어 건드리지 않는다.
