-- 신체 속성 (USER-003 ⑲). 톺아보기(RANK-004) 조건 필터의 원천이며 선택 입력이다.
-- 타 사용자에게 값을 노출하지 않고 필터 모집단 판정에만 쓴다.
ALTER TABLE users
    ADD COLUMN birth_year SMALLINT NULL,
    ADD COLUMN weight_kg  SMALLINT NULL;
