-- 랭크 보드 (RANK-005)
--
-- 세그먼트 보드는 한 암장·기간(climb_date 범위)의 기록을 사용자별로 모은다.
-- 기존 인덱스는 선행 컬럼이 user_id 또는 climb_date 라 암장 고정 조회에 쓰이지 않는다.
CREATE INDEX idx_record_gym_climb_date_user ON records (gym_id, climb_date, user_id);
