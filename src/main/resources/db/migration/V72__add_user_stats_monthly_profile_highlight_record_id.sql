-- =====================================================================
-- user_stats.monthly_profile_highlight_record_id — 사용자가 고정한 이번달 하이라이트 기록 (USER-007)
--
-- 월 판정은 그 기록의 climb_date 에서 파생하므로 달이 바뀌면 값이 남아 있어도 조회 시 자동
-- 무효가 된다. 별도 이력 테이블을 두지 않는 이유이기도 하다.
--
-- 조건부 실행인 이유: 브랜치 병합 순서가 유동적이라 같은 컬럼이 먼저 들어온 DB 에서도
-- 재실행 가능해야 한다 (V67 선례).
-- =====================================================================
SET @needs_add = (
    SELECT COUNT(*) = 0
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'user_stats'
      AND column_name = 'monthly_profile_highlight_record_id'
);

SET @ddl = IF(@needs_add,
    'ALTER TABLE user_stats ADD COLUMN monthly_profile_highlight_record_id BIGINT NULL',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
