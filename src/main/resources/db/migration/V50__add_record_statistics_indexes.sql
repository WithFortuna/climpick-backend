-- HISTORY-004 성장 통계
-- 기간 조회(BETWEEN)와 평생 조회(IS NOT NULL) 가 전부 (user_id, climb_date) 로 좁힌다.
-- 이 인덱스가 없으면 모든 통계 API 가 records 전체를 훑는다.
CREATE INDEX idx_record_user_climb_date ON records (user_id, climb_date);
