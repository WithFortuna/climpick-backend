-- =====================================================================
-- user_stats.record_count → record_with_video_count
--
-- 이 컬럼이 세는 것은 '기록'이 아니라 '영상이 달린 공개 기록'이다 — 완등이어도 영상이 없으면
-- 프로필 영상 목록에 뜨지 않고, 이 컬럼에도 잡히지 않는다. record_count 라는 이름은 영상 없는
-- 기록까지 포함하는 것처럼 읽혀 보정 배치가 실제로 영상 없는 기록을 세는 버그를 낳았다.
-- 세는 대상을 이름에 담아 같은 오해가 반복되지 않게 한다.
--
-- 조건부 실행인 이유: 이 rename 이 V65 시절 히스토리 밖에서 이미 적용된 DB 가 있다
-- (2026-08-30 배포 사고 — record_count 부재로 V67 실패, 롤백까지 실패). 컬럼이 남아 있을 때만
-- rename 하고, 이미 rename 된 DB 에서는 no-op 으로 통과시켜 어느 상태에서든 재실행 가능하게 한다.
-- =====================================================================
SET @needs_rename = (
    SELECT COUNT(*)
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'user_stats'
      AND column_name = 'record_count'
);

SET @ddl = IF(@needs_rename > 0,
    'ALTER TABLE user_stats CHANGE COLUMN record_count record_with_video_count INT NOT NULL DEFAULT 0',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
