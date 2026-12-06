-- 사용자가 실제로 클라이밍한 날짜. 업로드/등록 시각(created_at)과 별개로 클라이언트가 전달한다.
-- 기존 행 호환을 위해 NULL 허용.
ALTER TABLE records
    ADD COLUMN climb_date DATE AFTER climb_result;
