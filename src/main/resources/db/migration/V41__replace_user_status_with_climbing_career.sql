-- =====================================================================
-- 클라이밍 경력: 자유 문자열 users.status → enum users.climbing_career
--
-- status 는 명세에 없는 자유 입력 필드였고("초보" 등), USER-002/003 의 '클라이밍 경력'을
-- 사실상 대신하고 있었다. 허용값을 고정한 enum 으로 교체한다.
-- 기존 값은 자유 입력이라 무손실 매핑이 불가능하므로 대표값만 백필하고 나머지는 NULL(미입력)로 둔다.
-- =====================================================================
ALTER TABLE users
    ADD COLUMN climbing_career VARCHAR(20) NULL AFTER bio;

UPDATE users SET climbing_career = 'BEGINNER' WHERE status IN ('초보', '입문', 'BEGINNER');
UPDATE users SET climbing_career = 'INTERMEDIATE' WHERE status IN ('중급', 'INTERMEDIATE');
UPDATE users SET climbing_career = 'ADVANCED' WHERE status IN ('고급', '상급', 'ADVANCED');
UPDATE users SET climbing_career = 'EXPERT' WHERE status IN ('전문가', 'EXPERT');

ALTER TABLE users
    ADD CONSTRAINT chk_users_climbing_career
        CHECK (climbing_career IS NULL
               OR climbing_career IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'));

-- users.status 에 걸린 CHECK 제약은 없다(chk_users_role / chk_users_account_status 뿐)
ALTER TABLE users DROP COLUMN status;
