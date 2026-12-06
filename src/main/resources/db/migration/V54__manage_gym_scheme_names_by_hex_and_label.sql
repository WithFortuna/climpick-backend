-- 난이도·홀드 색의 이름 관리 방식을 바꾼다.
-- 서버가 모든 색을 열거할 수 없으므로 색은 앱 컬러피커가 고른 hex 를 그대로 보관하고,
-- 색으로 표현되지 않는 난이도(V3 등)는 label 로 둔다.
--
-- gym_hold_colors : name 제거, 기존 hex_code 를 필수 컬럼으로 승격
-- gym_difficulties: name -> type(COLOR|LABEL) + hex_code + label
--
-- 레거시 이름은 전부 label 로 옮긴다. 한글 이름을 hex 로 되돌릴 근거가 없고,
-- LABEL 로 두면 표기가 그대로 보존되므로 무손실이다. 색으로 바꿀지는 관리자가 검수에서 정한다.

-- ---------------------------------------------------------------------------
-- 1. gym_hold_colors : hex 를 유일한 색 표현으로
-- ---------------------------------------------------------------------------
-- V11 에서 hex_code 는 nullable 로 만들어졌다. 필수로 승격하기 전에 빈 값을 메운다.
UPDATE gym_hold_colors
SET hex_code = '#9E9E9E'
WHERE hex_code IS NULL
   OR hex_code = '';

ALTER TABLE gym_hold_colors
    DROP COLUMN name,
    MODIFY COLUMN hex_code VARCHAR(7) NOT NULL;

-- 어느 체계 제보에서 비롯된 항목인지 역참조. 영상 업로드에서 바로 제안된 항목은 NULL 이다.
ALTER TABLE gym_hold_colors
    ADD COLUMN report_id BIGINT NULL AFTER gym_id,
    ADD CONSTRAINT fk_gym_hold_color_report
        FOREIGN KEY (report_id) REFERENCES gym_hold_color_reports (gym_hold_color_report_id);

-- ---------------------------------------------------------------------------
-- 2. gym_difficulties : type + hex_code + label
-- ---------------------------------------------------------------------------
ALTER TABLE gym_difficulties
    ADD COLUMN type     VARCHAR(20) NOT NULL DEFAULT 'LABEL' AFTER standard_difficulty_id,
    ADD COLUMN hex_code VARCHAR(7) NULL AFTER type,
    ADD COLUMN label    VARCHAR(50) NULL AFTER hex_code;

UPDATE gym_difficulties
SET type  = 'LABEL',
    label = name;

ALTER TABLE gym_difficulties
    DROP COLUMN name,
    ADD CONSTRAINT ck_gym_difficulty_naming
        CHECK ((type = 'COLOR' AND hex_code IS NOT NULL AND label IS NULL)
            OR (type = 'LABEL' AND label IS NOT NULL AND hex_code IS NULL));

ALTER TABLE gym_difficulties
    ADD COLUMN report_id BIGINT NULL AFTER gym_id,
    ADD CONSTRAINT fk_gym_difficulty_report
        FOREIGN KEY (report_id) REFERENCES gym_difficulty_reports (gym_difficulty_report_id);

-- ---------------------------------------------------------------------------
-- 3. 제보 payload(JSON) 를 새 항목 스키마로 변환한다.
--    변환하지 않으면 검수 대기 큐의 역직렬화가 깨진다.
--    payload 키는 SNAKE_CASE 다 (JsonConverterSupport.MAPPER).
--
--    JSON_ARRAYAGG 는 그룹 내 순서를 보장하지 않아 제보 항목 순서가 뒤집힌다.
--    GROUP_CONCAT 은 ORDER BY 를 지원하므로 원본 배열 순서를 그대로 유지할 수 있다.
-- ---------------------------------------------------------------------------
-- GROUP_CONCAT 기본 상한(1024B)은 제보 payload 를 조용히 잘라낸다. 넉넉히 올린다.
SET SESSION group_concat_max_len = 1048576;

-- 난이도: {"name":"흰색","sort_order":0} -> {"type":"LABEL","hex_code":null,"label":"흰색","sort_order":0}
UPDATE gym_difficulty_reports r
    JOIN (SELECT r2.gym_difficulty_report_id AS id,
                 CAST(CONCAT('[', GROUP_CONCAT(
                         JSON_OBJECT(
                                 'type', 'LABEL',
                                 'hex_code', NULL,
                                 'label', jt.name,
                                 'sort_order', jt.sort_order
                         )
                         ORDER BY jt.ordinality SEPARATOR ','), ']') AS JSON) AS new_payload
          FROM gym_difficulty_reports r2
                   JOIN JSON_TABLE(r2.payload, '$[*]' COLUMNS (
                       ordinality FOR ORDINALITY,
                       name VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci PATH '$.name',
                       sort_order INT PATH '$.sort_order'
                       )) jt
          GROUP BY r2.gym_difficulty_report_id) x ON x.id = r.gym_difficulty_report_id
SET r.payload = x.new_payload;

-- 홀드 색: {"name":"빨강","hex_code":"#FF0000","sort_order":0} -> {"hex_code":"#FF0000","sort_order":0}
UPDATE gym_hold_color_reports r
    JOIN (SELECT r2.gym_hold_color_report_id AS id,
                 CAST(CONCAT('[', GROUP_CONCAT(
                         JSON_OBJECT(
                                 'hex_code', COALESCE(NULLIF(jt.hex_code, ''), '#9E9E9E'),
                                 'sort_order', jt.sort_order
                         )
                         ORDER BY jt.ordinality SEPARATOR ','), ']') AS JSON) AS new_payload
          FROM gym_hold_color_reports r2
                   JOIN JSON_TABLE(r2.payload, '$[*]' COLUMNS (
                       ordinality FOR ORDINALITY,
                       hex_code VARCHAR(7) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci PATH '$.hex_code',
                       sort_order INT PATH '$.sort_order'
                       )) jt
          GROUP BY r2.gym_hold_color_report_id) x ON x.id = r.gym_hold_color_report_id
SET r.payload = x.new_payload;
