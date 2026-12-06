-- 화제의 클라이머 알림(PR8). 끝에 붙는 nullable 컬럼이라 INSTANT DDL 이고,
-- Blue-Green 겹침 중 구버전의 INSERT 도 컬럼 없이 그대로 동작한다.
-- MySQL DDL 은 즉시 커밋되고 ADD COLUMN IF NOT EXISTS 가 없다. 한 파일에 ALTER 를 둘 넣으면 뒤쪽만 실패했을 때
-- 재실행이 중복 컬럼으로 막히므로, 마이그레이션 하나에 ALTER 하나만 둔다(notification_settings 는 V113).
-- INSTANT 여도 잠깐 MDL 을 잡는다. notifications 는 쓰기가 잦아 대기가 길어지면 뒤 쿼리가 막히므로 5초 안에 못 잡으면 실패시킨다.
-- Flyway 는 앱 커넥션 풀을 쓰므로 끝에서 세션 값을 되돌린다.
SET SESSION lock_wait_timeout = 5;
ALTER TABLE notifications ADD COLUMN contest_round_id BIGINT NULL;
SET SESSION lock_wait_timeout = DEFAULT;
