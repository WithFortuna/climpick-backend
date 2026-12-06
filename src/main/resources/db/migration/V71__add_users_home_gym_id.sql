-- =====================================================================
-- users.home_gym_id — 사용자가 지정한 홈짐 (USER-008)
--
-- 모듈 간 FK 를 두지 않는 관례를 따른다. 암장이 비활성화되거나 삭제돼도 이 값은 남고,
-- 조회 시점에 활성 여부를 판정해 폴백한다.
--
-- 조건부 실행인 이유: 브랜치 병합 순서가 유동적이라 같은 컬럼이 먼저 들어온 DB 에서도
-- 재실행 가능해야 한다 (V67 선례).
-- =====================================================================
SET @needs_add = (
    SELECT COUNT(*) = 0
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'users'
      AND column_name = 'home_gym_id'
);

SET @ddl = IF(@needs_add,
    'ALTER TABLE users ADD COLUMN home_gym_id BIGINT NULL',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
