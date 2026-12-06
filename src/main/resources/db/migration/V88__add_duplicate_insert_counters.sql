-- 멱등 삽입(INSERT ... ON DUPLICATE KEY UPDATE)에서 "신규 삽입(1)"과 "이미 있음(2)"을 구분하기 위한 카운터.
-- 중복 삽입이 올 때마다 1 씩 올라 값이 반드시 바뀌므로, 반환 행 수는 드라이버의 found-rows / affected-rows 모드와 무관하게 2 다.
-- INSERT IGNORE 를 대체한다 — IGNORE 는 중복 키 외의 오류(NOT NULL, 길이 초과, FK)까지 경고로 강등하고,
-- 중복 행에 공유 락을 걸어 뒤따르는 FOR UPDATE 재조회와 데드락이 난다.
-- DEFAULT 가 있는 컬럼을 끝에 더하는 것이라 INSTANT DDL 이고, 롤링 배포 중 구버전의 INSERT IGNORE 도 이 컬럼 없이 그대로 동작한다.
ALTER TABLE record_ai_scorings ADD COLUMN duplicate_request_count INT NOT NULL DEFAULT 0;
ALTER TABLE notifications ADD COLUMN duplicate_event_count INT NOT NULL DEFAULT 0;
