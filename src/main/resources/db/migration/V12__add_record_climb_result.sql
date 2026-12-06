-- 기록(영상)의 등반 결과(성공/실패). 업로드 1차 등록 시 클라이언트가 전달한다.
-- 기존 행 호환을 위해 NULL 허용. (요청 DTO 에서는 필수로 검증)
ALTER TABLE records
    ADD COLUMN climb_result VARCHAR(20) AFTER status;
